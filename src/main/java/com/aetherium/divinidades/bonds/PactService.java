package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.memory.DivineMemoryStore;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Ciclo de vida de los pactos: proponer, aceptar, rechazar, negociar, renovar, cumplir, romper y expirar.
 * Cada cambio se registra en el historial y en la memoria de la divinidad. Los cambios de estado son atómicos
 * y solo se aplican desde un estado de origen válido, por lo que un pacto no puede resucitar ni duplicarse.
 */
public final class PactService {
    public static final String PLAYER = "PLAYER";
    public static final String DIVINITY = "DIVINITY";

    public record PactEvent(String type, Pact pact, long at) {}

    private static final String COLUMNS = "id, grantor_id, recipient_kind, recipient_id, created_at, activated_at, expires_at, "
            + "duration_ms, status, conditions, benefits, obligations, breach, revision, renews_id";

    private final DivineMemoryStore db;
    private final FavorabilityService favor;
    private final List<Consumer<PactEvent>> listeners = new CopyOnWriteArrayList<>();

    public PactService(DivineMemoryStore db, FavorabilityService favor) throws SQLException {
        this.db = db;
        this.favor = favor;
        db.update("CREATE TABLE IF NOT EXISTS pacts(id TEXT PRIMARY KEY, grantor_id TEXT NOT NULL, recipient_kind TEXT NOT NULL, "
                + "recipient_id TEXT NOT NULL, created_at INTEGER NOT NULL, activated_at INTEGER NOT NULL DEFAULT 0, "
                + "expires_at INTEGER NOT NULL DEFAULT 0, duration_ms INTEGER NOT NULL, status TEXT NOT NULL, conditions TEXT NOT NULL, "
                + "benefits TEXT NOT NULL, obligations TEXT NOT NULL, breach TEXT NOT NULL, revision INTEGER NOT NULL DEFAULT 1, renews_id TEXT)");
        db.update("CREATE TABLE IF NOT EXISTS pact_history(id INTEGER PRIMARY KEY AUTOINCREMENT, pact_id TEXT NOT NULL, "
                + "at INTEGER NOT NULL, event TEXT NOT NULL, note TEXT NOT NULL)");
        db.update("CREATE INDEX IF NOT EXISTS idx_pacts_recipient ON pacts(recipient_id, status)");
    }

    public void addListener(Consumer<PactEvent> listener) { listeners.add(listener); }

    // ------------------------------------------------------------------ creación y negociación

    public Pact propose(String grantorId, String recipientKind, String recipientId, String conditions, String benefits,
                        String obligations, String breachConsequence, long durationMillis, long now) throws SQLException {
        if (!PLAYER.equals(recipientKind) && !DIVINITY.equals(recipientKind)) throw new IllegalArgumentException("Tipo de receptor inválido.");
        if (grantorId.equals(recipientId)) throw new IllegalArgumentException("Una divinidad no puede pactar consigo misma.");
        if (blank(conditions) || blank(benefits)) throw new IllegalArgumentException("Un pacto necesita condiciones y beneficios.");
        return db.transaction(() -> {
            long open = db.query("SELECT COUNT(*) FROM pacts WHERE grantor_id=? AND recipient_id=? AND status IN ('PROPOSED','NEGOTIATING','ACTIVE')",
                    rs -> rs.getLong(1), grantorId, recipientId).get(0);
            if (open > 0) throw new IllegalStateException("Ya existe un pacto abierto entre ambos.");
            String id = UUID.randomUUID().toString();
            db.update("INSERT INTO pacts(id, grantor_id, recipient_kind, recipient_id, created_at, duration_ms, status, conditions, benefits, "
                            + "obligations, breach, revision, renews_id) VALUES(?,?,?,?,?,?,'PROPOSED',?,?,?,?,1,NULL)",
                    id, grantorId, recipientKind, recipientId, now, Math.max(0L, durationMillis), conditions, benefits,
                    nullToEmpty(obligations), nullToEmpty(breachConsequence));
            history(id, now, "PROPOSED", grantorId + " propone el pacto");
            return byId(id).orElseThrow();
        });
    }

    /** El receptor acepta o rechaza una propuesta. */
    public Pact respond(String pactId, String recipientId, boolean accept, long now) throws SQLException {
        Pact p = require(pactId);
        if (!p.recipientId().equals(recipientId)) throw new IllegalArgumentException("Ese pacto no está dirigido a ti.");
        if (p.status() != Pact.Status.PROPOSED) throw new IllegalStateException("El pacto ya no está pendiente de respuesta.");
        return accept ? activate(p, now, "aceptado por el receptor") : close(p, Pact.Status.REJECTED, now, "rechazado por el receptor", "PACT_REJECTED");
    }

    /** El receptor propone nuevas condiciones; la divinidad decide después con decideCounter. */
    public Pact counter(String pactId, String recipientId, String conditions, String benefits, String obligations,
                        String breach, long now) throws SQLException {
        Pact p = require(pactId);
        if (!p.recipientId().equals(recipientId)) throw new IllegalArgumentException("Ese pacto no está dirigido a ti.");
        if (p.status() != Pact.Status.PROPOSED) throw new IllegalStateException("Solo se negocia una propuesta pendiente.");
        if (blank(conditions) || blank(benefits)) throw new IllegalArgumentException("La contraoferta necesita condiciones y beneficios.");
        int changed = db.update("UPDATE pacts SET status='NEGOTIATING', conditions=?, benefits=?, obligations=?, breach=?, revision=revision+1 "
                + "WHERE id=? AND status='PROPOSED'", conditions, benefits, nullToEmpty(obligations), nullToEmpty(breach), pactId);
        if (changed != 1) throw new IllegalStateException("El pacto cambió mientras tanto.");
        history(pactId, now, "COUNTER", "El receptor propone nuevas condiciones (revisión " + (p.revision() + 1) + ")");
        return require(pactId);
    }

    public Pact decideCounter(String pactId, boolean accept, long now) throws SQLException {
        Pact p = require(pactId);
        if (p.status() != Pact.Status.NEGOTIATING) throw new IllegalStateException("El pacto no está en negociación.");
        return accept ? activate(p, now, "contraoferta aceptada por la divinidad")
                : close(p, Pact.Status.REJECTED, now, "contraoferta rechazada por la divinidad", "COUNTER_REJECTED");
    }

    private Pact activate(Pact p, long now, String note) throws SQLException {
        long expires = p.permanent() ? 0 : now + p.durationMillis();
        int changed = db.update("UPDATE pacts SET status='ACTIVE', activated_at=?, expires_at=? WHERE id=? AND status IN ('PROPOSED','NEGOTIATING')",
                now, expires, p.id());
        if (changed != 1) throw new IllegalStateException("El pacto cambió mientras tanto.");
        if (p.renewsId() != null) db.update("UPDATE pacts SET status='COMPLETED' WHERE id=? AND status='ACTIVE'", p.renewsId());
        history(p.id(), now, "ACTIVATED", note);
        Pact updated = require(p.id());
        episode(updated, "Pacto activo con " + p.recipientId() + ": " + p.conditions(), 7, now);
        fire("ACTIVATED", updated, now);
        return updated;
    }

    /** Renovación: nueva propuesta con los mismos términos que reemplaza al pacto activo cuando se acepte. */
    public Pact renew(String pactId, long newDurationMillis, long now) throws SQLException {
        Pact p = require(pactId);
        if (p.status() != Pact.Status.ACTIVE && p.status() != Pact.Status.EXPIRED) throw new IllegalStateException("Solo se renuevan pactos activos o expirados.");
        return db.transaction(() -> {
            String id = UUID.randomUUID().toString();
            db.update("INSERT INTO pacts(id, grantor_id, recipient_kind, recipient_id, created_at, duration_ms, status, conditions, benefits, "
                            + "obligations, breach, revision, renews_id) VALUES(?,?,?,?,?,?,'PROPOSED',?,?,?,?,1,?)",
                    id, p.grantorId(), p.recipientKind(), p.recipientId(), now, Math.max(0L, newDurationMillis), p.conditions(),
                    p.benefits(), p.obligations(), p.breachConsequence(), p.id());
            history(id, now, "PROPOSED", "Renovación del pacto " + p.id());
            return byId(id).orElseThrow();
        });
    }

    // ------------------------------------------------------------------ cumplimiento

    public void recordFulfillment(String pactId, String note, long now) throws SQLException {
        Pact p = require(pactId);
        if (p.status() != Pact.Status.ACTIVE) throw new IllegalStateException("El pacto no está activo.");
        history(pactId, now, "FULFILLMENT", note);
    }

    /** Las obligaciones se cumplieron: el pacto termina bien y la divinidad lo recuerda. */
    public Pact complete(String pactId, long now) throws SQLException {
        Pact p = require(pactId);
        Pact done = close(p, Pact.Status.COMPLETED, now, "cumplido", "COMPLETED");
        favorFor(p, FavorKind.PACT_KEPT, "Pacto cumplido", now);
        episode(done, "El pacto con " + p.recipientId() + " se cumplió", 7, now);
        return done;
    }

    /** Incumplimiento: queda registrado en la memoria y en la favorabilidad, con las consecuencias ya pactadas. */
    public Pact breach(String pactId, String note, long now) throws SQLException {
        Pact p = require(pactId);
        if (p.status() != Pact.Status.ACTIVE) throw new IllegalStateException("Solo se puede incumplir un pacto activo.");
        Pact broken = close(p, Pact.Status.BROKEN, now, nullToEmpty(note), "BROKEN");
        favorFor(p, FavorKind.PACT_BROKEN, "Pacto traicionado", now);
        episode(broken, "Traición: " + p.recipientId() + " incumplió el pacto (" + p.conditions() + ")", 9, now);
        return broken;
    }

    public Pact cancel(String pactId, String reason, long now) throws SQLException {
        return close(require(pactId), Pact.Status.CANCELLED, now, reason, "CANCELLED");
    }

    /** Marca como expirados los pactos temporales cuyo plazo terminó. Devuelve cuántos. */
    public int expireDue(long now) throws SQLException {
        List<String> ids = db.query("SELECT id FROM pacts WHERE status='ACTIVE' AND expires_at>0 AND expires_at<=?", rs -> rs.getString(1), now);
        int n = 0;
        for (String id : ids) {
            if (db.update("UPDATE pacts SET status='EXPIRED' WHERE id=? AND status='ACTIVE'", id) == 1) {
                history(id, now, "EXPIRED", "plazo cumplido");
                fire("EXPIRED", require(id), now);
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ consultas

    public Optional<Pact> byId(String id) throws SQLException {
        return db.query("SELECT " + COLUMNS + " FROM pacts WHERE id=?", PactService::map, id).stream().findFirst();
    }

    public List<Pact> forRecipient(String recipientId, int limit) throws SQLException {
        return db.query("SELECT " + COLUMNS + " FROM pacts WHERE recipient_id=? ORDER BY created_at DESC LIMIT ?", PactService::map,
                recipientId, Math.max(1, Math.min(100, limit)));
    }

    public List<Pact> forGrantor(String grantorId, int limit) throws SQLException {
        return db.query("SELECT " + COLUMNS + " FROM pacts WHERE grantor_id=? ORDER BY created_at DESC LIMIT ?", PactService::map,
                grantorId, Math.max(1, Math.min(100, limit)));
    }

    public List<String> history(String pactId) throws SQLException {
        return db.query("SELECT at, event, note FROM pact_history WHERE pact_id=? ORDER BY id",
                rs -> rs.getLong(1) + " " + rs.getString(2) + ": " + rs.getString(3), pactId);
    }

    // ------------------------------------------------------------------ internos

    private Pact require(String id) throws SQLException {
        return byId(id).orElseThrow(() -> new IllegalArgumentException("No existe el pacto " + id));
    }

    private Pact close(Pact p, Pact.Status to, long now, String note, String event) throws SQLException {
        String from = switch (to) {
            case COMPLETED, BROKEN -> "'ACTIVE'";
            case REJECTED -> "'PROPOSED','NEGOTIATING'";
            default -> "'PROPOSED','NEGOTIATING','ACTIVE'";
        };
        int changed = db.update("UPDATE pacts SET status=? WHERE id=? AND status IN (" + from + ")", to.name(), p.id());
        if (changed != 1) throw new IllegalStateException("El pacto no puede pasar a " + to + " desde su estado actual.");
        history(p.id(), now, event, note);
        Pact updated = require(p.id());
        fire(to.name(), updated, now);
        return updated;
    }

    private void favorFor(Pact p, FavorKind kind, String note, long now) throws SQLException {
        if (!PLAYER.equals(p.recipientKind())) return;
        try { favor.record(p.grantorId(), UUID.fromString(p.recipientId()), kind, 1.0, note, now); }
        catch (IllegalArgumentException ex) { /* receptor sin UUID válido: no hay favorabilidad que registrar */ }
    }

    private void episode(Pact p, String text, int importance, long now) throws SQLException {
        db.addEpisode(p.grantorId(), p.recipientId(), "PACT", text, importance, now, null);
    }

    private void history(String pactId, long now, String event, String note) throws SQLException {
        db.update("INSERT INTO pact_history(pact_id, at, event, note) VALUES(?,?,?,?)", pactId, now, event, nullToEmpty(note));
    }

    private void fire(String type, Pact pact, long now) {
        PactEvent event = new PactEvent(type, pact, now);
        for (Consumer<PactEvent> l : listeners) {
            try { l.accept(event); } catch (RuntimeException ignored) { /* un receptor defectuoso no debe afectar al pacto */ }
        }
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static String nullToEmpty(String s) { return s == null ? "" : s; }

    private static Pact map(ResultSet rs) throws SQLException {
        return new Pact(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getLong(5), rs.getLong(6),
                rs.getLong(7), rs.getLong(8), Pact.Status.valueOf(rs.getString(9)), rs.getString(10), rs.getString(11),
                rs.getString(12), rs.getString(13), rs.getInt(14), rs.getString(15));
    }
}
