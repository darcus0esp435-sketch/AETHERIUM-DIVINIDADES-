package com.aetherium.divinidades.notice;

import com.aetherium.divinidades.bonds.FavorKind;
import com.aetherium.divinidades.bonds.FavorService;
import com.aetherium.divinidades.bonds.FavorabilityService;
import com.aetherium.divinidades.bonds.PactService;
import com.aetherium.divinidades.bonds.PactTerms;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.sponsorship.BudgetService;
import com.aetherium.divinidades.sponsorship.Reward;
import com.aetherium.divinidades.sponsorship.TransactionLedger;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Avisos de las divinidades que piden respuesta (aceptar o rechazar): regalos y propuestas de servicio. Persisten, así que
 * un jugador desconectado los encuentra al volver. Rechazar un regalo devuelve su coste al presupuesto de la divinidad; un
 * aviso sin respuesta caduca sin consecuencias.
 */
public final class NoticeService {
    public static final String ANONYMOUS_TITLE = "Un regalo anónimo";

    public record Result(List<String> messages) {}

    private static final String COLUMNS = "id, entity_id, player_id, kind, title, message, payload, status, created_at, expires_at";

    private final DivineMemoryStore db;
    private final DivineIdentityRegistry identities;
    private final TransactionLedger ledger;
    private final PactService pacts;
    private final FavorabilityService favor;
    private final BudgetService budget;
    private final FavorService favors;
    private final long ttlMillis;
    private volatile Consumer<String> deliver = tx -> { };
    private volatile Consumer<Notice> presenter = n -> { };

    public NoticeService(DivineMemoryStore db, DivineIdentityRegistry identities, TransactionLedger ledger, PactService pacts,
                         FavorabilityService favor, BudgetService budget, FavorService favors, long ttlMillis) throws SQLException {
        this.db = db; this.identities = identities; this.ledger = ledger; this.pacts = pacts; this.favor = favor;
        this.budget = budget; this.favors = favors; this.ttlMillis = ttlMillis;
        db.update("CREATE TABLE IF NOT EXISTS notices(id TEXT PRIMARY KEY, entity_id TEXT NOT NULL, player_id TEXT NOT NULL, kind TEXT NOT NULL, "
                + "title TEXT NOT NULL, message TEXT NOT NULL, payload TEXT NOT NULL, status TEXT NOT NULL, created_at INTEGER NOT NULL, "
                + "expires_at INTEGER NOT NULL, resolved_at INTEGER NOT NULL DEFAULT 0)");
        db.update("CREATE INDEX IF NOT EXISTS idx_notices_player ON notices(player_id, status)");
    }

    /** Constructor compatible con integraciones anteriores que todavía no inyectan FavorService. */
    public NoticeService(DivineMemoryStore db, DivineIdentityRegistry identities, TransactionLedger ledger, PactService pacts,
                         FavorabilityService favor, BudgetService budget, long ttlMillis) throws SQLException {
        this(db, identities, ledger, pacts, favor, budget, new FavorService(db, favor), ttlMillis);
    }

    /** Qué hacer para entregar un regalo aceptado (normalmente SponsorshipService.deliver). */
    public void setDeliver(Consumer<String> deliver) { this.deliver = deliver; }
    /** Cómo se muestra un aviso nuevo al jugador (normalmente abrir la ventana). */
    public void setPresenter(Consumer<Notice> presenter) { this.presenter = presenter; }

    // ------------------------------------------------------------------ creación

    /** Ofrece al jugador un regalo ya registrado en el libro de transacciones. No se entrega hasta que lo acepte. */
    public Notice createGift(DivineProfile p, UUID player, String txId, Reward reward, boolean anonymous, String reason, long now) throws SQLException {
        if (!ledger.offer(txId)) throw new IllegalStateException("La transacción no se puede ofrecer.");
        String title = anonymous ? ANONYMOUS_TITLE : "Regalo divino";
        return insert(p.id(), player, Notice.Kind.GIFT, title, NoticeText.gift(p, reward, reason), txId, now);
    }

    /** Presenta al jugador una propuesta de pacto ya creada («¿quieres servirme?»). */
    public Notice createPactOffer(DivineProfile p, UUID player, String pactId, PactTerms terms, long now) throws SQLException {
        return insert(p.id(), player, Notice.Kind.PACT, "Propuesta de servicio", NoticeText.pact(p, terms), pactId, now);
    }

    /** Presenta al jugador un favor ya registrado por la divinidad. */
    public Notice createFavorOffer(DivineProfile p, UUID player, FavorService.Favor favor, long days, long now) throws SQLException {
        return insert(p.id(), player, Notice.Kind.FAVOR, "Un favor", NoticeText.favor(p, favor.description(), days), favor.id(), now);
    }

    private Notice insert(String entityId, UUID player, Notice.Kind kind, String title, String message, String payload, long now) throws SQLException {
        String id = UUID.randomUUID().toString();
        db.update("INSERT INTO notices(id, entity_id, player_id, kind, title, message, payload, status, created_at, expires_at) VALUES(?,?,?,?,?,?,?,'PENDING',?,?)",
                id, entityId, player.toString(), kind.name(), title, message, payload, now, now + ttlMillis);
        Notice notice = byId(id).orElseThrow();
        try { presenter.accept(notice); } catch (RuntimeException ignored) { /* el aviso queda guardado aunque falle la presentación */ }
        return notice;
    }

    // ------------------------------------------------------------------ respuesta

    public Result resolve(String noticeId, UUID player, boolean accept, long now) throws SQLException {
        Notice n = byId(noticeId).orElseThrow(() -> new IllegalArgumentException("No existe ese aviso."));
        if (!n.playerId().equals(player)) throw new IllegalArgumentException("Ese aviso no es tuyo.");
        if (db.update("UPDATE notices SET status=?, resolved_at=? WHERE id=? AND status='PENDING'",
                accept ? "ACCEPTED" : "REJECTED", now, noticeId) != 1) throw new IllegalStateException("Ese aviso ya fue respondido.");
        try {
            return switch (n.kind()) {
                case GIFT -> accept ? acceptGift(n, now) : rejectGift(n, now, true);
                case PACT -> answerPact(n, player, accept, now);
                case FAVOR -> answerFavor(n, player, accept, now);
            };
        } catch (SQLException | RuntimeException ex) {
            db.update("UPDATE notices SET status='PENDING', resolved_at=0 WHERE id=?", noticeId); // la acción falló: sigue pendiente
            throw ex;
        }
    }

    private Result acceptGift(Notice n, long now) throws SQLException {
        if (!ledger.acceptOffer(n.payload())) throw new IllegalStateException("El regalo ya no está disponible.");
        db.addEpisode(n.entityId(), n.playerId().toString(), "GIFT", "El jugador aceptó mi regalo", 5, now, null);
        deliver.accept(n.payload());
        return new Result(List.of("§aHas aceptado el regalo."));
    }

    private Result rejectGift(Notice n, long now, boolean byPlayer) throws SQLException {
        if (ledger.declineOffer(n.payload())) {
            Optional<DivineProfile> p = identities.get(n.entityId());
            ledger.byId(n.payload()).ifPresent(tx -> p.ifPresent(profile -> {
                try { budget.refund(profile, tx.costAc(), now); } catch (SQLException ex) { throw new IllegalStateException(ex); }
            }));
            if (byPlayer) {
                db.addEpisode(n.entityId(), n.playerId().toString(), "GIFT", "El jugador rechazó mi regalo", 4, now, null);
                // Una divinidad orgullosa se toma mal un desaire; las demás no.
                if (p.isPresent() && p.get().trait(Trait.PRIDE) >= 70)
                    favor.record(n.entityId(), n.playerId(), FavorKind.DISPLEASED, 0.5, "Rechazó mi regalo", now);
            }
        }
        return new Result(List.of(byPlayer ? "§7Has rechazado el regalo. No tienes ninguna obligación." : "§7El regalo ha caducado."));
    }

    private Result answerPact(Notice n, UUID player, boolean accept, long now) throws SQLException {
        pacts.respond(n.payload(), player.toString(), accept, now);
        return new Result(List.of(accept ? "§aHas sellado un pacto. Se recordará quién lo cumpla y quién lo traicione."
                : "§7Has rechazado la propuesta. No tienes ninguna obligación."));
    }

    private Result answerFavor(Notice n, UUID player, boolean accept, long now) throws SQLException {
        if (accept) {
            favors.accept(n.payload(), player, now);
            return new Result(List.of("§aHas aceptado el favor. Cuando lo cumplas, la divinidad lo recordará."));
        }
        favors.decline(n.payload(), player, now);
        return new Result(List.of("§7Has rechazado el favor. No ocurre nada más."));
    }

    /** Caduca los avisos sin respuesta. Un regalo caducado se cancela y devuelve su coste; una propuesta de pacto sigue disponible en la ficha. */
    public int expireDue(long now) throws SQLException {
        int n = 0;
        for (Notice notice : db.query("SELECT " + COLUMNS + " FROM notices WHERE status='PENDING' AND expires_at<=?", NoticeService::map, now)) {
            if (db.update("UPDATE notices SET status='EXPIRED', resolved_at=? WHERE id=? AND status='PENDING'", now, notice.id()) != 1) continue;
            if (notice.kind() == Notice.Kind.GIFT) rejectGift(notice, now, false);
            if (notice.kind() == Notice.Kind.FAVOR) favors.expireUnaccepted(notice.payload());
            n++;
        }
        return n;
    }

    // ------------------------------------------------------------------ consultas

    public Optional<Notice> byId(String id) throws SQLException {
        return db.query("SELECT " + COLUMNS + " FROM notices WHERE id=?", NoticeService::map, id).stream().findFirst();
    }

    public List<Notice> pending(UUID player, long now) throws SQLException {
        return db.query("SELECT " + COLUMNS + " FROM notices WHERE player_id=? AND status='PENDING' AND expires_at>? ORDER BY created_at",
                NoticeService::map, player.toString(), now);
    }

    private static Notice map(java.sql.ResultSet rs) throws SQLException {
        return new Notice(rs.getString(1), rs.getString(2), UUID.fromString(rs.getString(3)), Notice.Kind.valueOf(rs.getString(4)),
                rs.getString(5), rs.getString(6), rs.getString(7), Notice.Status.valueOf(rs.getString(8)), rs.getLong(9), rs.getLong(10));
    }
}
