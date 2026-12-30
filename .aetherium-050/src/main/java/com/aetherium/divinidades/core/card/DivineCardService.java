package com.aetherium.divinidades.core.card;

import com.aetherium.divinidades.bonds.FavorKind;
import com.aetherium.divinidades.bonds.FavorabilityService;
import com.aetherium.divinidades.bonds.Pact;
import com.aetherium.divinidades.bonds.PactService;
import com.aetherium.divinidades.identity.CardInfo;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.manifest.Icon;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.sponsorship.RewardPlanner;
import com.aetherium.divinidades.sponsorship.Reward;
import com.aetherium.divinidades.sponsorship.TransactionLedger;
import com.aetherium.divinidades.state.DivineStateStore;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Lógica de la ficha de una divinidad: qué ve el jugador y qué hace cada botón. Los pactos, el patrocinio, el sello
 * y el estigma siguen las mismas reglas de seguridad que el resto del plugin (libro de transacciones, entrega única).
 */
public final class DivineCardService {
    public record Settings(long sealCooldownMillis, long stigmaCooldownMillis, int stigmaSeconds, long renewDurationMillis) {
        public static Settings defaults() { return new Settings(7 * DAY, DAY, 300, 14 * DAY); }
    }
    public record ActionResult(List<String> messages, boolean close) {}
    public enum Patronage { LOCKED, PENDING, ACTIVE }

    private static final long DAY = 86_400_000L;

    private final DivineMemoryStore db;
    private final DivineStateStore state;
    private final DivineIdentityRegistry identities;
    private final PactService pacts;
    private final FavorabilityService favor;
    private final TransactionLedger ledger;
    private final Consumer<String> deliver;
    private final Random random;
    private final Settings settings;

    public DivineCardService(DivineMemoryStore db, DivineStateStore state, DivineIdentityRegistry identities, PactService pacts,
                             FavorabilityService favor, TransactionLedger ledger, Consumer<String> deliver, Random random, Settings settings) {
        this.db = db; this.state = state; this.identities = identities; this.pacts = pacts; this.favor = favor;
        this.ledger = ledger; this.deliver = deliver; this.random = random; this.settings = settings;
    }

    // ------------------------------------------------------------------ conocimiento

    /** Un jugador solo ve la ficha de las divinidades que ya conoce: se le han presentado, tiene un pacto o recibió un patrocinio identificado. */
    public boolean isKnown(UUID player, String entityId) throws SQLException {
        if (state.getBoolean(entityId, "known." + player, false)) return true;
        for (Pact p : pacts.forRecipient(player.toString(), 50)) if (p.grantorId().equals(entityId)) return true;
        return ledger.countDeliveredIdentified(entityId, player) > 0;
    }

    public void markKnown(String entityId, UUID player, long now) throws SQLException {
        state.putBoolean(entityId, "known." + player, true, now);
    }

    public List<DivineProfile> knownBy(UUID player) throws SQLException {
        List<DivineProfile> out = new ArrayList<>();
        for (DivineProfile p : identities.all()) if (isKnown(player, p.id())) out.add(p);
        return out;
    }

    // ------------------------------------------------------------------ estado

    public Patronage patronage(UUID player, String entityId, long now) throws SQLException {
        boolean pending = false;
        for (Pact p : pacts.forRecipient(player.toString(), 50)) {
            if (!p.grantorId().equals(entityId)) continue;
            if (p.status() == Pact.Status.ACTIVE) return Patronage.ACTIVE;
            if (p.status() == Pact.Status.PROPOSED) pending = true;
        }
        if (ledger.countDelivered(entityId, player, now - 30 * DAY) > 0) return Patronage.ACTIVE;
        return pending ? Patronage.PENDING : Patronage.LOCKED;
    }

    public long cooldownLeft(UUID player, String entityId, CardAction action, long now) throws SQLException {
        long last = state.getLong(entityId, "card." + action.name() + "." + player, 0);
        long period = action == CardAction.SEAL ? settings.sealCooldownMillis() : settings.stigmaCooldownMillis();
        return last == 0 ? 0 : Math.max(0, last + period - now);
    }

    private Optional<Pact> findPact(UUID player, String entityId, Pact.Status... statuses) throws SQLException {
        for (Pact p : pacts.forRecipient(player.toString(), 50)) {
            if (!p.grantorId().equals(entityId)) continue;
            for (Pact.Status s : statuses) if (p.status() == s) return Optional.of(p);
        }
        return Optional.empty();
    }

    public CardView view(UUID player, String entityId, long now) throws SQLException {
        DivineProfile p = identities.get(entityId).orElseThrow(() -> new IllegalArgumentException("No existe esa divinidad."));
        CardInfo info = identities.card(entityId);
        String heading = p.displayName() + ", " + categoryLabel(p.category()) + (info.epithet().isEmpty() ? "" : " " + info.epithet());
        String domain = p.domain().isBlank() ? "" : p.domain().substring(0, 1).toUpperCase(Locale.ROOT) + p.domain().substring(1);

        Patronage patronage = patronage(player, entityId, now);
        long sealLeft = cooldownLeft(player, entityId, CardAction.SEAL, now);
        long stigmaLeft = cooldownLeft(player, entityId, CardAction.STIGMA, now);
        List<String> status = new ArrayList<>();
        status.add(switch (patronage) {
            case LOCKED -> "Patrocinio por desbloquear";
            case PENDING -> "Patrocinio: propuesta pendiente";
            case ACTIVE -> "Patrocinio activo";
        });
        status.add(patronage != Patronage.ACTIVE ? "Sello: requiere patrocinio" : sealLeft > 0 ? "Sello: en enfriamiento" : "Sello: disponible");
        long worst = Math.max(sealLeft, stigmaLeft);
        status.add("Enfriamiento: " + (worst > 0 ? formatDuration(worst) : "ninguno"));

        Optional<Pact> pending = findPact(player, entityId, Pact.Status.PROPOSED);
        Optional<Pact> active = findPact(player, entityId, Pact.Status.ACTIVE);
        Optional<Pact> renewable = active.isPresent() ? active : findPact(player, entityId, Pact.Status.EXPIRED);
        Optional<Pact> any = findPact(player, entityId, Pact.Status.values());
        boolean ready = patronage == Patronage.ACTIVE;

        Map<CardAction, CardView.Button> buttons = new EnumMap<>(CardAction.class);
        buttons.put(CardAction.CONTRACT, new CardView.Button(any.isPresent(), any.isPresent() ? "Ver los términos de tu pacto" : "No tienes contrato con " + p.displayName()));
        buttons.put(CardAction.ACCEPT, new CardView.Button(pending.isPresent(), pending.isPresent() ? "Aceptar la propuesta de pacto" : "No hay ninguna propuesta pendiente"));
        buttons.put(CardAction.REJECT, new CardView.Button(pending.isPresent(), pending.isPresent() ? "Rechazar la propuesta (sin consecuencias)" : "No hay ninguna propuesta pendiente"));
        buttons.put(CardAction.RENEW, new CardView.Button(renewable.isPresent() && pending.isEmpty(),
                renewable.isPresent() ? "Pedir la renovación de tu pacto" : "No tienes un pacto que renovar"));
        buttons.put(CardAction.CANCEL, new CardView.Button(active.isPresent(), active.isPresent() ? "Terminar el pacto (la divinidad lo recordará)" : "No tienes un pacto activo"));
        buttons.put(CardAction.SEAL, new CardView.Button(ready && sealLeft == 0,
                !ready ? "Requiere patrocinio" : sealLeft > 0 ? "Disponible en " + formatDuration(sealLeft) : "Recibir el sello de " + p.displayName()));
        buttons.put(CardAction.STIGMA, new CardView.Button(ready && stigmaLeft == 0,
                !ready ? "Requiere patrocinio" : stigmaLeft > 0 ? "Disponible en " + formatDuration(stigmaLeft) : "Activar el estigma: " + describeBlessing(p)));
        buttons.put(CardAction.CLOSE, new CardView.Button(true, "Cerrar la ficha"));
        return new CardView(entityId, p.displayName(), heading, domain, status, info.lore(), info.portrait(), buttons);
    }

    // ------------------------------------------------------------------ acciones

    public ActionResult execute(UUID player, String playerName, String entityId, CardAction action, long now) throws SQLException {
        DivineProfile p = identities.get(entityId).orElseThrow(() -> new IllegalArgumentException("No existe esa divinidad."));
        CardView view = view(player, entityId, now);
        if (!view.enabled(action)) return new ActionResult(List.of("§7" + view.buttons().get(action).hint() + "."), false);
        String me = player.toString();
        switch (action) {
            case CLOSE:
                return new ActionResult(List.of(), true);
            case CONTRACT: {
                Pact pact = findPact(player, entityId, Pact.Status.ACTIVE, Pact.Status.PROPOSED, Pact.Status.NEGOTIATING, Pact.Status.EXPIRED)
                        .or(() -> safeAny(player, entityId)).orElseThrow();
                List<String> lines = new ArrayList<>();
                lines.add("§d" + p.displayName() + " §7· pacto " + pact.status());
                lines.add("§7Condiciones: §f" + pact.conditions());
                lines.add("§7Beneficios: §f" + pact.benefits());
                lines.add("§7Obligaciones: §f" + pact.obligations());
                lines.add("§7Si se incumple: §f" + pact.breachConsequence());
                lines.add("§7Duración: §f" + (pact.permanent() ? "permanente" : pact.durationMillis() / DAY + " días"));
                return new ActionResult(lines, false);
            }
            case ACCEPT: {
                Pact pact = findPact(player, entityId, Pact.Status.PROPOSED).orElseThrow();
                pacts.respond(pact.id(), me, true, now);
                return new ActionResult(List.of("§aHas sellado un pacto con §e" + p.displayName() + "§a. Se recordará quién lo cumpla y quién lo traicione."), false);
            }
            case REJECT: {
                Pact pact = findPact(player, entityId, Pact.Status.PROPOSED).orElseThrow();
                pacts.respond(pact.id(), me, false, now);
                return new ActionResult(List.of("§7Has rechazado la propuesta de §e" + p.displayName() + "§7. No tienes ninguna obligación."), false);
            }
            case RENEW: {
                Pact pact = findPact(player, entityId, Pact.Status.ACTIVE, Pact.Status.EXPIRED).orElseThrow();
                int score = favor.score(p, player, now);
                double chance = Math.min(95, 40 + p.trait(Trait.GENEROSITY) * 0.4 + p.trait(Trait.EMPATHY) * 0.2);
                if (score >= 0 && random.nextInt(100) < chance) {
                    long duration = pact.permanent() ? settings.renewDurationMillis() : Math.max(settings.renewDurationMillis(), pact.durationMillis());
                    pacts.renew(pact.id(), duration, now);
                    db.addEpisode(entityId, me, "PACT", playerName + " pidió renovar el pacto y acepté", 5, now, null);
                    return new ActionResult(List.of("§a" + p.displayName() + " propone renovar el pacto. Pulsa §eAceptar§a para confirmarlo."), false);
                }
                db.addEpisode(entityId, me, "PACT", playerName + " pidió renovar el pacto y me negué por ahora", 4, now, null);
                return new ActionResult(List.of("§7" + p.displayName() + " no desea renovar el pacto por ahora."), false);
            }
            case CANCEL: {
                Pact pact = findPact(player, entityId, Pact.Status.ACTIVE).orElseThrow();
                pacts.cancel(pact.id(), "cancelado por el jugador", now);
                favor.record(entityId, player, FavorKind.DISPLEASED, 0.5, "Pacto cancelado por el jugador", now);
                db.addEpisode(entityId, me, "PACT", playerName + " canceló nuestro pacto", 6, now, null);
                return new ActionResult(List.of("§7Has terminado el pacto con §e" + p.displayName() + "§7. Lo recordará."), false);
            }
            case SEAL: {
                Reward reward = new Reward(Reward.Kind.ITEM, 0, "SEAL", 1, "Sello de " + p.displayName(), Icon.GIFT);
                String tx = ledger.create(entityId, player, reward, false, "SEAL", "Sello divino", now);
                state.putLong(entityId, "card.SEAL." + player, now, now);
                db.addEpisode(entityId, me, "SEAL", "Entregué mi sello a " + playerName, 5, now, "tx:" + tx);
                deliver.accept(tx);
                return new ActionResult(List.of("§dRecibes el sello de §e" + p.displayName() + "§d."), false);
            }
            case STIGMA: {
                RewardPlanner.BlessingKind kind = RewardPlanner.blessingOf(p);
                Reward reward = new Reward(Reward.Kind.BLESSING, 0, kind.name(), settings.stigmaSeconds(), "Estigma de " + p.displayName(), Icon.BLESSING);
                String tx = ledger.create(entityId, player, reward, false, "STIGMA", "Estigma divino", now);
                state.putLong(entityId, "card.STIGMA." + player, now, now);
                db.addEpisode(entityId, me, "STIGMA", "Presté mi estigma a " + playerName, 5, now, "tx:" + tx);
                deliver.accept(tx);
                return new ActionResult(List.of("§dEl estigma de §e" + p.displayName() + "§d se activa."), false);
            }
            default:
                return new ActionResult(List.of(), false);
        }
    }

    private Optional<Pact> safeAny(UUID player, String entityId) {
        try { return findPact(player, entityId, Pact.Status.values()); } catch (SQLException ex) { return Optional.empty(); }
    }

    // ------------------------------------------------------------------ textos

    public static String categoryLabel(DivineCategory c) {
        return switch (c) {
            case GOD -> "Dios";
            case GODDESS -> "Diosa";
            case DEMON_GOD -> "Dios demonio";
            case DEMON_GODDESS -> "Diosa demonio";
            case FORGOTTEN_GOD -> "Dios olvidado";
            case CONSTELLATION -> "Constelación";
            case MYTHICAL_ENTITY -> "Entidad mítica";
            case DEMIGOD -> "Semidiós";
            case GUARDIAN -> "Guardián";
            case SPIRIT -> "Espíritu";
        };
    }

    static String describeBlessing(DivineProfile p) {
        return switch (RewardPlanner.blessingOf(p)) {
            case PROTECTION -> "protección";
            case FORTUNE -> "fortuna";
            case STRENGTH -> "fuerza";
            case SWIFTNESS -> "ligereza";
            case REGENERATION -> "vitalidad";
        };
    }

    public static String formatDuration(long millis) {
        long minutes = Math.max(1, millis / 60_000L);
        long days = minutes / 1440, hours = (minutes % 1440) / 60, mins = minutes % 60;
        if (days > 0) return days + " d " + hours + " h";
        if (hours > 0) return hours + " h " + mins + " min";
        return mins + " min";
    }

    /** Parte un texto largo en líneas de como máximo width caracteres, para los textos emergentes. */
    public static List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (word.isEmpty()) continue;
            if (line.length() > 0 && line.length() + 1 + word.length() > width) { lines.add(line.toString()); line.setLength(0); }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }
}
