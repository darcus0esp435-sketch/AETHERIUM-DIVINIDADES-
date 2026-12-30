package com.aetherium.divinidades.sponsorship;

import com.aetherium.divinidades.awareness.DivineAwareness;
import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.awareness.InterestTracker;
import com.aetherium.divinidades.awareness.Observation;
import com.aetherium.divinidades.awareness.ObservationListener;
import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.emotions.Mood;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.integration.EconomyGateway;
import com.aetherium.divinidades.integration.ItemDeliveryGateway;
import com.aetherium.divinidades.manifest.Icon;
import com.aetherium.divinidades.manifest.ManifestationDisplay;
import com.aetherium.divinidades.manifest.Revelation;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.notice.NoticeService;
import com.aetherium.divinidades.protection.ProtectionGuard;
import com.aetherium.divinidades.protection.ProtectionGuard.ActionKind;
import com.aetherium.divinidades.protection.ProtectionGuard.Decision;
import com.aetherium.divinidades.protection.ProtectionGuard.ProposedAction;
import com.aetherium.divinidades.sponsorship.TransactionLedger.Tx;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Patrocinio divino: una divinidad que observa a un jugador puede ayudarlo por iniciativa propia, sin pacto previo y sin
 * crear deudas ni obligaciones. La IA solo propone; este servicio valida (protección de Aevian, presupuesto de la
 * divinidad, límites y anti-bucles), registra la transacción y entrega de forma segura mediante las pasarelas oficiales.
 */
public final class SponsorshipService implements ObservationListener {
    private static final long DAY = 86_400_000L;

    private final JavaPlugin plugin;
    private final DivineMemoryStore db;
    private final BudgetService budget;
    private final TransactionLedger ledger;
    private final ProtectionGuard guard;
    private final ManifestationDisplay display;
    private final DivineIdentityRegistry identities;
    private final InterestTracker interest;
    private final Random random;
    private final NoticeService notices;

    public SponsorshipService(JavaPlugin plugin, DivineMemoryStore db, BudgetService budget, TransactionLedger ledger,
                              ProtectionGuard guard, ManifestationDisplay display, DivineIdentityRegistry identities,
                              InterestTracker interest, Random random, NoticeService notices) throws SQLException {
        this.plugin = plugin; this.db = db; this.budget = budget; this.ledger = ledger; this.guard = guard;
        this.display = display; this.identities = identities; this.interest = interest; this.random = random; this.notices = notices;
        db.update("CREATE TABLE IF NOT EXISTS recurring_sponsorships(entity_id TEXT NOT NULL, player_id TEXT NOT NULL, interval_ms INTEGER NOT NULL, "
                + "remaining INTEGER NOT NULL, next_at INTEGER NOT NULL, active INTEGER NOT NULL, PRIMARY KEY(entity_id, player_id))");
    }

    private FileConfiguration cfg() { return plugin.getConfig(); }

    private SponsorshipValidator.Limits limits() {
        return new SponsorshipValidator.Limits(
                (long) (cfg().getDouble("sponsorship.pair-cooldown-hours", 6.0) * 3_600_000L),
                cfg().getInt("sponsorship.max-per-player-per-day", 3),
                cfg().getInt("sponsorship.max-per-entity-per-day", 5),
                cfg().getLong("sponsorship.max-reward-ac", 2000L));
    }

    // ------------------------------------------------------------------ decisión

    @Override public void onObserved(Observed o) {
        if (!cfg().getBoolean("sponsorship.enabled", true)) return;
        Observation obs = o.observation();
        if (obs.detail().startsWith(DivineAwareness.CHAT_MARK)) return; // comentar en el chat nunca genera dinero
        if (!triggers(obs.type()) || !o.level().atLeast(InterestLevel.INTEREST)) return;
        DivineProfile p = o.profile();
        if (p.trait(Trait.PRIDE) >= 70 && obs.significance() < 7) return; // el orgulloso solo recompensa el valor demostrado
        double chance = 10 + p.trait(Trait.GENEROSITY) * 0.4 + o.level().ordinal() * 6 + obs.significance() * 2
                + o.mood().level(Mood.JOY) * 0.2 + o.mood().level(Mood.AMUSED) * 0.1 - p.trait(Trait.PRIDE) * 0.1;
        if (random.nextInt(100) >= Math.max(5, Math.min(80, chance))) return;
        long now = System.currentTimeMillis();
        try {
            long available = budget.available(p, now);
            Optional<Reward> plan = RewardPlanner.plan(p, o.level(), obs.significance(), available,
                    cfg().getLong("sponsorship.max-reward-ac", 2000L), random);
            if (plan.isEmpty()) return;
            SponsorshipType type = SponsorshipType.of(obs.type(), obs.significance());
            boolean issued = issue(p, obs.playerId(), obs.playerName(), plan.get(), o.level(), type,
                    obs.type() + (obs.detail().isEmpty() ? "" : ": " + obs.detail()), now);
            if (issued) maybeStartRecurring(p, obs.playerId(), o.level(), now);
        } catch (SQLException | RuntimeException ex) {
            plugin.getLogger().warning("Patrocinio descartado: " + ex.getMessage());
        }
    }

    private static boolean triggers(ObservationType t) {
        return t != ObservationType.PACT_BETRAYED && t != ObservationType.OFFERING_MADE;
    }

    private boolean decideAnonymous(DivineProfile p, InterestLevel level) {
        boolean demonic = p.category() == DivineCategory.DEMON_GOD || p.category() == DivineCategory.DEMON_GODDESS;
        return (p.trait(Trait.PRIDE) >= 60 && random.nextInt(100) < 50) || (demonic && random.nextInt(100) < 40)
                || (!level.atLeast(InterestLevel.HIGH_INTEREST) && random.nextInt(100) < 30);
    }

    /** Valida, descuenta el presupuesto, registra la transacción y programa la entrega. Devuelve true si se emitió. */
    private boolean issue(DivineProfile p, UUID player, String playerName, Reward reward, InterestLevel level,
                          SponsorshipType type, String reason, long now) throws SQLException {
        ActionKind kind = switch (reward.kind()) {
            case AC -> ActionKind.GRANT_MONEY;
            case ITEM -> ActionKind.GRANT_ITEM;
            case BLESSING -> ActionKind.GRANT_BENEFIT;
        };
        if (guard.evaluate(new ProposedAction(kind, p.id(), "patrocinio")).decision() == Decision.DENY) return false;
        SponsorshipValidator.Limits limits = limits();
        boolean anonymous = decideAnonymous(p, level);
        String txId = db.transaction(() -> {
            SponsorshipValidator.Counts counts = new SponsorshipValidator.Counts(
                    ledger.countPair(p.id(), player, now - limits.pairCooldownMillis()),
                    ledger.countPlayer(player, now - DAY), ledger.countEntity(p.id(), now - DAY));
            if (SponsorshipValidator.denialReason(limits, counts, reward).isPresent()) return null;
            if (!budget.spend(p, reward.costAc(), now)) return null;
            return ledger.create(p.id(), player, reward, anonymous, type.name(), reason, now);
        });
        if (txId == null) return false;
        db.addEpisode(p.id(), player.toString(), "SPONSORSHIP",
                "Patrociné a " + playerName + " con " + reward.bigText() + (anonymous ? " (anónimo)" : "") + " por: " + reason, 6, now, "tx:" + txId);
        // Por defecto el jugador decide: el regalo se le ofrece en una ventana y solo se entrega si lo acepta.
        if (notices != null && cfg().getBoolean("sponsorship.require-acceptance", true)) notices.createGift(p, player, txId, reward, anonymous, reason, now);
        else deliver(txId);
        return true;
    }

    // ------------------------------------------------------------------ patrocinio recurrente

    private void maybeStartRecurring(DivineProfile p, UUID player, InterestLevel level, long now) throws SQLException {
        if (!cfg().getBoolean("sponsorship.recurring.enabled", true)) return;
        if (!level.atLeast(InterestLevel.FASCINATION) || p.trait(Trait.GENEROSITY) < 60 || random.nextInt(100) >= 20) return;
        long active = db.query("SELECT COUNT(*) FROM recurring_sponsorships WHERE entity_id=? AND active=1", rs -> rs.getLong(1), p.id()).get(0);
        if (active >= cfg().getInt("sponsorship.recurring.max-per-entity", 3)) return;
        long interval = (long) (Math.max(12.0, cfg().getDouble("sponsorship.recurring.interval-hours", 48.0)) * 3_600_000L);
        int total = Math.max(1, Math.min(20, cfg().getInt("sponsorship.recurring.max-total", 5)));
        db.update("INSERT OR IGNORE INTO recurring_sponsorships(entity_id, player_id, interval_ms, remaining, next_at, active) VALUES(?,?,?,?,?,1)",
                p.id(), player.toString(), interval, total, now + interval);
        db.addEpisode(p.id(), player.toString(), "SPONSORSHIP", "Decidí apoyar periódicamente a este jugador", 7, now, null);
    }

    /** Procesa los patrocinios recurrentes vencidos. Una entidad que pierde el interés deja de patrocinar. */
    public void processRecurring(long now) {
        try {
            List<String[]> due = db.query("SELECT entity_id, player_id, interval_ms, remaining FROM recurring_sponsorships WHERE active=1 AND next_at<=?",
                    rs -> new String[]{rs.getString(1), rs.getString(2), Long.toString(rs.getLong(3)), Integer.toString(rs.getInt(4))}, now);
            for (String[] row : due) {
                Optional<DivineProfile> found = identities.get(row[0]);
                UUID player = UUID.fromString(row[1]);
                long interval = Long.parseLong(row[2]);
                int remaining = Integer.parseInt(row[3]) - 1;
                boolean keep = found.isPresent() && remaining > 0;
                if (found.isPresent()) {
                    DivineProfile p = found.get();
                    InterestLevel level = interest.level(p, p.id(), player, now);
                    if (!level.atLeast(InterestLevel.INTEREST)) keep = false; // perdió el interés
                    else {
                        Optional<Reward> plan = RewardPlanner.plan(p, level, 3, budget.available(p, now),
                                Math.min(300, cfg().getLong("sponsorship.max-reward-ac", 2000L)), random);
                        if (plan.isPresent()) issue(p, player, "tu protegido", plan.get(), level, SponsorshipType.RECURRING, "patrocinio recurrente", now);
                    }
                }
                db.update("UPDATE recurring_sponsorships SET remaining=?, next_at=?, active=? WHERE entity_id=? AND player_id=?",
                        Math.max(0, remaining), now + interval, keep, row[0], row[1]);
            }
        } catch (SQLException | RuntimeException ex) {
            plugin.getLogger().warning("Patrocinios recurrentes: " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------------ entrega

    /** Inicia la entrega de una transacción pendiente. Seguro de llamar varias veces: solo una puede completarse. */
    public void deliver(String txId) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Optional<Tx> tx = ledger.byId(txId);
                if (tx.isEmpty() || !ledger.claim(txId)) return;
                plugin.getServer().getScheduler().runTask(plugin, () -> perform(tx.get()));
            } catch (SQLException | RuntimeException ex) {
                plugin.getLogger().warning("Entrega fallida para " + txId + ": " + ex.getMessage());
            }
        });
    }

    /** Reintenta todo lo pendiente de un jugador (al entrar o con /divclaim). */
    public void claimAll(UUID player) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try { for (Tx tx : ledger.pendingFor(player)) deliver(tx.id()); }
            catch (SQLException | RuntimeException ex) { plugin.getLogger().warning("Reclamación fallida: " + ex.getMessage()); }
        });
    }

    private enum Outcome { DELIVERED, OFFLINE, INVENTORY_FULL, ECONOMY_UNAVAILABLE, REJECTED }

    /** Hilo principal: aquí se tocan el inventario, la economía y la pantalla del jugador. */
    private void perform(Tx tx) {
        Player player = plugin.getServer().getPlayer(tx.playerId());
        Outcome outcome;
        if (player == null || !player.isOnline()) outcome = Outcome.OFFLINE;
        else outcome = switch (tx.kind()) {
            case AC -> payMoney(tx);
            case ITEM -> giveItem(player, tx);
            case BLESSING -> BlessingEffects.apply(player, tx.item(), tx.amount()) ? Outcome.DELIVERED : Outcome.REJECTED;
        };
        if (outcome == Outcome.DELIVERED && player != null) announce(player, tx);
        if (outcome == Outcome.INVENTORY_FULL && player != null)
            player.sendMessage("§6Tienes un regalo divino pendiente, pero tu inventario está lleno. Libera espacio y usa §e/divclaim§6.");
        final Outcome result = outcome;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> finish(tx, result));
    }

    private Outcome payMoney(Tx tx) {
        EconomyGateway gateway = plugin.getServer().getServicesManager().load(EconomyGateway.class);
        if (gateway == null) return Outcome.ECONOMY_UNAVAILABLE;
        EconomyGateway.Result r = gateway.deposit(tx.playerId(), tx.costAc(), tx.id(), "Patrocinio divino: " + tx.reason());
        return switch (r) {
            case OK, DUPLICATE -> Outcome.DELIVERED;
            case UNAVAILABLE -> Outcome.ECONOMY_UNAVAILABLE;
            case REJECTED -> Outcome.REJECTED;
        };
    }

    private Outcome giveItem(Player player, Tx tx) {
        ItemDeliveryGateway gateway = plugin.getServer().getServicesManager().load(ItemDeliveryGateway.class);
        if (gateway != null) {
            return switch (gateway.deliver(tx.playerId(), tx.item(), tx.amount(), tx.id())) {
                case DELIVERED -> Outcome.DELIVERED;
                case INVENTORY_FULL -> Outcome.INVENTORY_FULL;
                case PLAYER_OFFLINE -> Outcome.OFFLINE;
                case REJECTED -> Outcome.REJECTED;
            };
        }
        String lore = tx.anonymous() ? "Regalo de un mecenas divino" : "Regalo divino de " + identities.get(tx.entityId()).map(DivineProfile::displayName).orElse("una divinidad");
        return switch (BukkitItemDelivery.give(player, tx.item(), tx.amount(), lore, tx.displayName())) {
            case DELIVERED -> Outcome.DELIVERED;
            case INVENTORY_FULL -> Outcome.INVENTORY_FULL;
            case REJECTED -> Outcome.REJECTED;
        };
    }

    private void announce(Player player, Tx tx) {
        Optional<DivineProfile> p = identities.get(tx.entityId());
        Icon icon = switch (tx.kind()) {
            case AC -> Icon.AC_COINS;
            case BLESSING -> Icon.BLESSING;
            case ITEM -> ItemCatalog.find(tx.item()).map(ItemCatalog.Entry::icon).orElse(Icon.GIFT);
        };
        Reward reward = new Reward(tx.kind(), tx.costAc(), tx.item(), tx.amount(), tx.displayName(), icon);
        Revelation revelation = tx.anonymous() ? Revelation.ANONYMOUS
                : (cfg().getBoolean("sponsorship.reveal-names", true) ? Revelation.IDENTIFIED : Revelation.PARTIAL);
        String subtitle = p.isPresent() ? SponsorshipText.subtitle(p.get(), revelation, tx.kind())
                : "Un mecenas desconocido te ha enviado un regalo";
        display.showReward(player, icon, reward.bigText(), subtitle);
    }

    private void finish(Tx tx, Outcome outcome) {
        try {
            long now = System.currentTimeMillis();
            switch (outcome) {
                case DELIVERED -> ledger.markDelivered(tx.id(), now);
                case OFFLINE -> ledger.release(tx.id(), TransactionLedger.PENDING_OFFLINE);
                case INVENTORY_FULL -> ledger.release(tx.id(), TransactionLedger.PENDING_INVENTORY);
                case ECONOMY_UNAVAILABLE -> ledger.release(tx.id(), TransactionLedger.PENDING_ECONOMY);
                case REJECTED -> {
                    ledger.release(tx.id(), TransactionLedger.FAILED);
                    identities.get(tx.entityId()).ifPresent(p -> {
                        try { budget.refund(p, tx.costAc(), now); } catch (SQLException ex) { plugin.getLogger().warning("Reembolso fallido: " + ex.getMessage()); }
                    });
                }
            }
        } catch (SQLException | RuntimeException ex) {
            plugin.getLogger().warning("No se pudo cerrar la transacción " + tx.id() + ": " + ex.getMessage());
        }
    }
}
