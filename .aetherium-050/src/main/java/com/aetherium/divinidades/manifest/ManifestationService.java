package com.aetherium.divinidades.manifest;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.awareness.ObservationListener;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.manifest.ManifestationComposer.Manifestation;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Decide si una observación se convierte en manifestación y la entrega sin saturar al jugador: agrupa los
 * acontecimientos cercanos, se queda con el más importante, y respeta intervalos, límites y preferencias.
 */
public final class ManifestationService implements ObservationListener {
    private record Candidate(UUID player, String entityId, Revelation revelation, Manifestation manifestation, int priority) {}

    private final JavaPlugin plugin;
    private final DivineMemoryStore db;
    private final ManifestationDisplay display;
    private final NotificationGate gate;
    private final PlayerNotifications prefs;
    private final Random random;
    private final DivineIdentityRegistry identities;
    private final Map<UUID, Candidate> pending = new ConcurrentHashMap<>();
    private volatile BiConsumer<String, UUID> directContact;
    private volatile BiConsumer<String, UUID> onIdentified;

    public ManifestationService(JavaPlugin plugin, DivineMemoryStore db, ManifestationDisplay display,
                                NotificationGate gate, PlayerNotifications prefs, DivineIdentityRegistry identities, Random random) throws SQLException {
        this.plugin = plugin;
        this.db = db;
        this.display = display;
        this.gate = gate;
        this.prefs = prefs;
        this.random = random;
        this.identities = identities;
        db.update("CREATE TABLE IF NOT EXISTS manifestations(id INTEGER PRIMARY KEY AUTOINCREMENT, entity_id TEXT NOT NULL, "
                + "player_id TEXT NOT NULL, revelation TEXT NOT NULL, text TEXT NOT NULL, created_at INTEGER NOT NULL)");
    }

    /** Receptor de las divinidades que deciden comunicarse personalmente (crea la invitación a un chat privado). */
    public void setDirectContact(BiConsumer<String, UUID> contact) { this.directContact = contact; }

    /** Se invoca cuando una divinidad se da a conocer al jugador (revelación identificada o directa). */
    public void setOnIdentified(BiConsumer<String, UUID> listener) { this.onIdentified = listener; }

    @Override public void onObserved(Observed o) {
        if (!plugin.getConfig().getBoolean("manifest.enabled", true)) return;
        InterestLevel level = o.level();
        if (level == InterestLevel.UNAWARE) return;
        boolean levelUp = level.ordinal() > o.previous().ordinal();
        if (!levelUp && random.nextInt(100) >= probability(level)) return;
        Revelation revelation = RevelationPolicy.choose(o.profile(), level, random);
        Tone tone = ManifestationComposer.toneFor(o.profile(), o.observation().type(), level, o.mood().dominant());
        Manifestation m = ManifestationComposer.compose(o.profile(), tone, revelation, o.observation().type());
        int priority = level.ordinal() * 10 + o.observation().significance();
        Candidate candidate = new Candidate(o.observation().playerId(), o.profile().id(), revelation, m, priority);
        pending.merge(candidate.player(), candidate, (a, b) -> b.priority() > a.priority() ? b : a);
    }

    private static int probability(InterestLevel level) {
        return switch (level) {
            case UNAWARE -> 0;
            case CURIOSITY, OCCASIONAL_OBSERVATION -> 25;
            case INTEREST -> 45;
            case HIGH_INTEREST -> 60;
            case FASCINATION, SPECIAL_BOND -> 80;
        };
    }

    /** Se invoca periódicamente fuera del hilo principal. Elige el mejor candidato de cada jugador y lo entrega. */
    public void flush(long now) {
        List<Candidate> due = new ArrayList<>();
        for (UUID player : new ArrayList<>(pending.keySet())) {
            Candidate c = pending.remove(player);
            if (c != null) due.add(c);
        }
        for (Candidate c : due) {
            try {
                var found = identities.get(c.entityId());
                if (found.isEmpty()) continue;
                PlayerNotifications.Group group = PlayerNotifications.Group.of(found.get().category());
                if (!prefs.allows(c.player(), group)) continue;
                if (!gate.tryAcquire(c.player(), now)) continue;
                plugin.getServer().getScheduler().runTask(plugin, () -> deliver(c));
            } catch (SQLException | RuntimeException ex) {
                plugin.getLogger().warning("Manifestación descartada: " + ex.getMessage());
            }
        }
    }

    private void deliver(Candidate c) {
        Player player = plugin.getServer().getPlayer(c.player());
        if (player == null || !player.isOnline()) return;
        display.showManifestation(player, c.manifestation().icon(), c.manifestation().text());
        if (c.revelation() == Revelation.IDENTIFIED || c.revelation() == Revelation.DIRECT) {
            BiConsumer<String, UUID> known = onIdentified;
            if (known != null) plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> known.accept(c.entityId(), c.player()));
        }
        if (c.revelation() == Revelation.DIRECT) {
            player.sendMessage("§7Esta divinidad quiere hablarte en privado. Usa §e/divinvite list§7 para responder.");
            BiConsumer<String, UUID> contact = directContact;
            if (contact != null) plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> contact.accept(c.entityId(), c.player()));
        }
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                long now = System.currentTimeMillis();
                db.update("INSERT INTO manifestations(entity_id, player_id, revelation, text, created_at) VALUES(?,?,?,?,?)",
                        c.entityId(), c.player().toString(), c.revelation().name(), c.manifestation().text(), now);
                db.addEpisode(c.entityId(), c.player().toString(), "MANIFESTATION",
                        "Me manifesté ante el jugador (" + c.revelation() + "): " + c.manifestation().text(), 3, now, null);
            } catch (SQLException | RuntimeException ex) {
                plugin.getLogger().warning("No se pudo registrar la manifestación: " + ex.getMessage());
            }
        });
    }

    /** Muestra un ejemplo al propio administrador (/aediv manifest-test). */
    public void test(Player player, Icon icon, String text) { display.showManifestation(player, icon, text); }
}
