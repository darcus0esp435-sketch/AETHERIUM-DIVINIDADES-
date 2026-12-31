package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.memory.DivineMemoryStore;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;

/**
 * Favores que una divinidad pide a un jugador. No son misiones repetitivas: cada divinidad decide si el jugador
 * merece que se le pida algo, limita los favores abiertos y espera un tiempo antes de volver a pedir.
 */
public final class FavorService {
    public enum Kind { DELIVER_MESSAGE, RECOVER_ITEM, INVESTIGATE, PROTECT_PLACE, JOIN_EXPEDITION, HELP_ENTITY, INTERCEDE, SPECIAL_OPPORTUNITY }
    public enum Status { PENDING, ACCEPTED, DONE, DECLINED, EXPIRED, FAILED }
    public record Favor(String id, String entityId, UUID playerId, Kind kind, String description, Status status,
                        long createdAt, long deadline) {}

    private static final long COOLDOWN_MILLIS = 3 * 86_400_000L;

    private final DivineMemoryStore db;
    private final FavorabilityService favorability;

    public FavorService(DivineMemoryStore db, FavorabilityService favorability) throws SQLException {
        this.db = db;
        this.favorability = favorability;
        db.update("CREATE TABLE IF NOT EXISTS favors(id TEXT PRIMARY KEY, entity_id TEXT NOT NULL, player_id TEXT NOT NULL, kind TEXT NOT NULL, "
                + "description TEXT NOT NULL, status TEXT NOT NULL, created_at INTEGER NOT NULL, deadline INTEGER NOT NULL)");
        db.update("CREATE INDEX IF NOT EXISTS idx_favors_player ON favors(player_id, status)");
    }

    /** ¿Considera esta divinidad que el jugador merece que se le pida un favor? Las orgullosas exigen más interés. */
    public static boolean worthAsking(DivineProfile p, InterestLevel level, int favorability) {
        InterestLevel required = p.trait(Trait.PRIDE) >= 70 ? InterestLevel.HIGH_INTEREST : InterestLevel.INTEREST;
        return level.atLeast(required) && favorability > -10;
    }

    public Favor ask(String entityId, UUID player, Kind kind, String description, long deadline, long now) throws SQLException {
        if (description == null || description.isBlank()) throw new IllegalArgumentException("El favor necesita una descripción.");
        return db.transaction(() -> {
            long open = db.query("SELECT COUNT(*) FROM favors WHERE entity_id=? AND player_id=? AND status IN ('PENDING','ACCEPTED')",
                    rs -> rs.getLong(1), entityId, player.toString()).get(0);
            if (open > 0) throw new IllegalStateException("Ya hay un favor abierto entre ambos.");
            long recent = db.query("SELECT COUNT(*) FROM favors WHERE entity_id=? AND player_id=? AND created_at>?",
                    rs -> rs.getLong(1), entityId, player.toString(), now - COOLDOWN_MILLIS).get(0);
            if (recent > 0) throw new IllegalStateException("Esta divinidad pidió un favor hace poco.");
            String id = UUID.randomUUID().toString();
            db.update("INSERT INTO favors(id, entity_id, player_id, kind, description, status, created_at, deadline) VALUES(?,?,?,?,?,'PENDING',?,?)",
                    id, entityId, player.toString(), kind.name(), description, now, deadline);
            db.addEpisode(entityId, player.toString(), "FAVOR", "Pedí un favor: " + description, 5, now, null);
            return byId(id).orElseThrow();
        });
    }

    public Favor accept(String id, UUID player, long now) throws SQLException {
        Favor f = owned(id, player);
        if (db.update("UPDATE favors SET status='ACCEPTED' WHERE id=? AND status='PENDING'", id) != 1) throw new IllegalStateException("El favor ya no está pendiente.");
        db.addEpisode(f.entityId(), player.toString(), "FAVOR", "El jugador aceptó mi favor", 5, now, null);
        return byId(id).orElseThrow();
    }

    public Favor decline(String id, UUID player, long now) throws SQLException {
        Favor f = owned(id, player);
        if (db.update("UPDATE favors SET status='DECLINED' WHERE id=? AND status='PENDING'", id) != 1) throw new IllegalStateException("El favor ya no está pendiente.");
        db.addEpisode(f.entityId(), player.toString(), "FAVOR", "El jugador rechazó mi favor", 3, now, null);
        return byId(id).orElseThrow();
    }

    /** Lo confirma el servidor, otro módulo o un administrador: nunca el propio jugador. */
    public Favor complete(String id, long now) throws SQLException {
        Favor f = byId(id).orElseThrow(() -> new IllegalArgumentException("No existe el favor."));
        if (db.update("UPDATE favors SET status='DONE' WHERE id=? AND status='ACCEPTED'", id) != 1) throw new IllegalStateException("El favor no estaba aceptado.");
        favorability.record(f.entityId(), f.playerId(), FavorKind.FAVOR_DONE, 1.0, "Favor cumplido", now);
        db.addEpisode(f.entityId(), f.playerId().toString(), "FAVOR", "Cumplió mi favor: " + f.description(), 7, now, null);
        return byId(id).orElseThrow();
    }

    /** Acontecimientos reales con los que se da por cumplido cada tipo de favor. */
    public static Set<ObservationType> completedBy(Kind kind) {
        return switch (kind) {
            case INVESTIGATE -> Set.of(ObservationType.DISCOVERED_PLACE, ObservationType.EXPLORED_WORLD, ObservationType.RIFT_PARTICIPATION);
            case HELP_ENTITY -> Set.of(ObservationType.HELPED_OTHERS);
            case JOIN_EXPEDITION -> Set.of(ObservationType.BOSS_DEFEATED, ObservationType.FACED_SUPERIOR);
            case PROTECT_PLACE -> Set.of(ObservationType.SURVIVED_DANGER);
            case DELIVER_MESSAGE, RECOVER_ITEM, INTERCEDE, SPECIAL_OPPORTUNITY -> Set.of();
        };
    }

    /** Cumple únicamente favores aceptados cuyo hecho correspondiente fue observado por el servidor. */
    public List<Favor> completeMatching(UUID player, ObservationType type, long now) throws SQLException {
        List<Favor> done = new ArrayList<>();
        for (Favor f : forPlayer(player, 50)) {
            if (f.status() != Status.ACCEPTED || !completedBy(f.kind()).contains(type)) continue;
            try { done.add(complete(f.id(), now)); }
            catch (IllegalStateException alreadyDone) { /* otro proceso lo completó antes */ }
        }
        return done;
    }

    /** Caduca un favor que el jugador no aceptó porque su aviso venció; no aplica penalización. */
    public boolean expireUnaccepted(String id) throws SQLException {
        return db.update("UPDATE favors SET status='EXPIRED' WHERE id=? AND status='PENDING'", id) == 1;
    }

    public int expireDue(long now) throws SQLException {
        List<Favor> due = db.query("SELECT id, entity_id, player_id, kind, description, status, created_at, deadline FROM favors "
                + "WHERE status IN ('PENDING','ACCEPTED') AND deadline>0 AND deadline<=?", FavorService::map, now);
        int n = 0;
        for (Favor f : due) {
            boolean accepted = f.status() == Status.ACCEPTED;
            if (db.update("UPDATE favors SET status=? WHERE id=? AND status=?", accepted ? "FAILED" : "EXPIRED", f.id(), f.status().name()) == 1) {
                if (accepted) favorability.record(f.entityId(), f.playerId(), FavorKind.FAVOR_FAILED, 1.0, "Favor aceptado y no cumplido", now);
                n++;
            }
        }
        return n;
    }

    public Optional<Favor> byId(String id) throws SQLException {
        return db.query("SELECT id, entity_id, player_id, kind, description, status, created_at, deadline FROM favors WHERE id=?", FavorService::map, id)
                .stream().findFirst();
    }

    public List<Favor> forPlayer(UUID player, int limit) throws SQLException {
        return db.query("SELECT id, entity_id, player_id, kind, description, status, created_at, deadline FROM favors WHERE player_id=? "
                + "ORDER BY created_at DESC LIMIT ?", FavorService::map, player.toString(), Math.max(1, Math.min(50, limit)));
    }

    private Favor owned(String id, UUID player) throws SQLException {
        Favor f = byId(id).orElseThrow(() -> new IllegalArgumentException("No existe el favor."));
        if (!f.playerId().equals(player)) throw new IllegalArgumentException("Ese favor no es tuyo.");
        return f;
    }

    private static Favor map(java.sql.ResultSet rs) throws SQLException {
        return new Favor(rs.getString(1), rs.getString(2), UUID.fromString(rs.getString(3)), Kind.valueOf(rs.getString(4)),
                rs.getString(5), Status.valueOf(rs.getString(6)), rs.getLong(7), rs.getLong(8));
    }
}
