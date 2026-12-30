package com.aetherium.divinidades.sponsorship;

import com.aetherium.divinidades.memory.DivineMemoryStore;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Libro de transacciones de patrocinios, regalos y bendiciones. Cada transacción tiene un identificador único y solo
 * puede entregarse una vez: la reclamación del estado es atómica (compare-and-set), así que ni un reinicio ni una
 * orden repetida pueden duplicar un objeto o una suma de dinero.
 */
public final class TransactionLedger {
    public static final String PENDING = "PENDING";
    public static final String DELIVERING = "DELIVERING";
    public static final String DELIVERED = "DELIVERED";
    public static final String PENDING_OFFLINE = "PENDING_OFFLINE";
    public static final String PENDING_INVENTORY = "PENDING_INVENTORY";
    public static final String PENDING_ECONOMY = "PENDING_ECONOMY";
    public static final String FAILED = "FAILED";
    public static final String REVIEW = "REVIEW";
    /** Regalo ofrecido al jugador, pendiente de que lo acepte o lo rechace. */
    public static final String OFFERED = "OFFERED";
    public static final String DECLINED = "DECLINED";

    public record Tx(String id, String entityId, UUID playerId, Reward.Kind kind, long costAc, String item, int amount,
                     String displayName, boolean anonymous, String sponsorshipType, String status, long createdAt, String reason) {}

    private static final String COLUMNS = "tx_id, entity_id, player_id, kind, cost_ac, item, amount, display_name, anonymous, type, status, created_at, reason";
    private final DivineMemoryStore db;

    public TransactionLedger(DivineMemoryStore db) throws SQLException {
        this.db = db;
        db.update("CREATE TABLE IF NOT EXISTS transactions(tx_id TEXT PRIMARY KEY, entity_id TEXT NOT NULL, player_id TEXT NOT NULL, "
                + "kind TEXT NOT NULL, cost_ac INTEGER NOT NULL, item TEXT, amount INTEGER NOT NULL, display_name TEXT NOT NULL, "
                + "anonymous INTEGER NOT NULL, type TEXT NOT NULL, status TEXT NOT NULL, created_at INTEGER NOT NULL, delivered_at INTEGER NOT NULL DEFAULT 0, reason TEXT NOT NULL)");
        db.update("CREATE INDEX IF NOT EXISTS idx_tx_player ON transactions(player_id, status)");
        db.update("CREATE INDEX IF NOT EXISTS idx_tx_pair ON transactions(entity_id, player_id, created_at)");
    }

    public String create(String entityId, UUID player, Reward reward, boolean anonymous, String type, String reason, long now) throws SQLException {
        String id = UUID.randomUUID().toString();
        db.update("INSERT INTO transactions(tx_id, entity_id, player_id, kind, cost_ac, item, amount, display_name, anonymous, type, status, created_at, reason) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                id, entityId, player.toString(), reward.kind().name(), reward.costAc(), reward.item(), reward.amount(),
                reward.displayName(), anonymous, type, PENDING, now, reason);
        return id;
    }

    /** Reclama la entrega de forma atómica. Solo una llamada puede obtener true para una misma transacción. */
    public boolean claim(String txId) throws SQLException {
        return db.update("UPDATE transactions SET status=? WHERE tx_id=? AND status IN (?,?,?,?)",
                DELIVERING, txId, PENDING, PENDING_OFFLINE, PENDING_INVENTORY, PENDING_ECONOMY) == 1;
    }

    public void markDelivered(String txId, long now) throws SQLException {
        db.update("UPDATE transactions SET status=?, delivered_at=? WHERE tx_id=? AND status=?", DELIVERED, now, txId, DELIVERING);
    }

    /** Devuelve la transacción a un estado pendiente (o final) tras un intento fallido. */
    public void release(String txId, String status) throws SQLException {
        db.update("UPDATE transactions SET status=? WHERE tx_id=? AND status=?", status, txId, DELIVERING);
    }

    /** Marca una transacción recién creada como ofrecida: no se entregará hasta que el jugador la acepte. */
    public boolean offer(String txId) throws SQLException {
        return db.update("UPDATE transactions SET status=? WHERE tx_id=? AND status=?", OFFERED, txId, PENDING) == 1;
    }

    /** El jugador acepta: pasa a pendiente de entrega. Solo una llamada puede aceptar la misma oferta. */
    public boolean acceptOffer(String txId) throws SQLException {
        return db.update("UPDATE transactions SET status=? WHERE tx_id=? AND status=?", PENDING, txId, OFFERED) == 1;
    }

    /** El jugador rechaza (o la oferta caduca): se cancela sin entregar nada. */
    public boolean declineOffer(String txId) throws SQLException {
        return db.update("UPDATE transactions SET status=? WHERE tx_id=? AND status=?", DECLINED, txId, OFFERED) == 1;
    }

    /** Aparca una transacción aún no entregada en otro estado pendiente (por ejemplo, jugador desconectado). */
    public void park(String txId, String status) throws SQLException {
        db.update("UPDATE transactions SET status=? WHERE tx_id=? AND status IN (?,?,?,?)", status, txId,
                PENDING, PENDING_OFFLINE, PENDING_INVENTORY, PENDING_ECONOMY);
    }

    /** Tras un reinicio, las entregas interrumpidas de dinero se reintentan (la economía es idempotente); las de objetos pasan a revisión para no duplicar. */
    public int recoverInterrupted() throws SQLException {
        int a = db.update("UPDATE transactions SET status=? WHERE status=? AND kind='AC'", PENDING_ECONOMY, DELIVERING);
        int b = db.update("UPDATE transactions SET status=? WHERE status=? AND kind<>'AC'", REVIEW, DELIVERING);
        return a + b;
    }

    public Optional<Tx> byId(String id) throws SQLException {
        return db.query("SELECT " + COLUMNS + " FROM transactions WHERE tx_id=?", TransactionLedger::map, id).stream().findFirst();
    }

    public List<Tx> pendingFor(UUID player) throws SQLException {
        return db.query("SELECT " + COLUMNS + " FROM transactions WHERE player_id=? AND status IN (?,?,?,?) ORDER BY created_at",
                TransactionLedger::map, player.toString(), PENDING, PENDING_OFFLINE, PENDING_INVENTORY, PENDING_ECONOMY);
    }

    public List<Tx> recent(int limit) throws SQLException {
        return db.query("SELECT " + COLUMNS + " FROM transactions ORDER BY created_at DESC LIMIT ?", TransactionLedger::map, Math.max(1, Math.min(50, limit)));
    }

    public long countPair(String entityId, UUID player, long since) throws SQLException {
        return db.query("SELECT COUNT(*) FROM transactions WHERE entity_id=? AND player_id=? AND created_at>=? AND status NOT IN ('FAILED','DECLINED')",
                rs -> rs.getLong(1), entityId, player.toString(), since).get(0);
    }

    public long countPlayer(UUID player, long since) throws SQLException {
        return db.query("SELECT COUNT(*) FROM transactions WHERE player_id=? AND created_at>=? AND status NOT IN ('FAILED','DECLINED')",
                rs -> rs.getLong(1), player.toString(), since).get(0);
    }

    public long countEntity(String entityId, long since) throws SQLException {
        return db.query("SELECT COUNT(*) FROM transactions WHERE entity_id=? AND created_at>=? AND status NOT IN ('FAILED','DECLINED')",
                rs -> rs.getLong(1), entityId, since).get(0);
    }

    /** Entregas completadas de esta divinidad a este jugador desde since. */
    public long countDelivered(String entityId, UUID player, long since) throws SQLException {
        return db.query("SELECT COUNT(*) FROM transactions WHERE entity_id=? AND player_id=? AND status=? AND created_at>=?",
                rs -> rs.getLong(1), entityId, player.toString(), DELIVERED, since).get(0);
    }

    /** Entregas completadas en las que la divinidad se dio a conocer (no anónimas). */
    public long countDeliveredIdentified(String entityId, UUID player) throws SQLException {
        return db.query("SELECT COUNT(*) FROM transactions WHERE entity_id=? AND player_id=? AND status=? AND anonymous=0",
                rs -> rs.getLong(1), entityId, player.toString(), DELIVERED).get(0);
    }

    private static Tx map(java.sql.ResultSet rs) throws SQLException {
        return new Tx(rs.getString(1), rs.getString(2), UUID.fromString(rs.getString(3)), Reward.Kind.valueOf(rs.getString(4)),
                rs.getLong(5), rs.getString(6), rs.getInt(7), rs.getString(8), rs.getInt(9) != 0, rs.getString(10),
                rs.getString(11), rs.getLong(12), rs.getString(13));
    }
}
