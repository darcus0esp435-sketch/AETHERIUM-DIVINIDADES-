package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.bonds.FavorabilityCalculator.FavorEvent;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.memory.DivineMemoryStore;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

/** Registro persistente de hechos de favorabilidad entre cada jugador y cada divinidad. */
public final class FavorabilityService {
    private final DivineMemoryStore db;

    public FavorabilityService(DivineMemoryStore db) throws SQLException {
        this.db = db;
        db.update("CREATE TABLE IF NOT EXISTS favor_events(id INTEGER PRIMARY KEY AUTOINCREMENT, entity_id TEXT NOT NULL, "
                + "player_id TEXT NOT NULL, kind TEXT NOT NULL, weight REAL NOT NULL, note TEXT NOT NULL, created_at INTEGER NOT NULL)");
        db.update("CREATE INDEX IF NOT EXISTS idx_favor_pair ON favor_events(entity_id, player_id)");
    }

    public void record(String entityId, UUID player, FavorKind kind, double weight, String note, long now) throws SQLException {
        db.update("INSERT INTO favor_events(entity_id, player_id, kind, weight, note, created_at) VALUES(?,?,?,?,?,?)",
                entityId, player.toString(), kind.name(), Math.max(0.1, Math.min(10.0, weight)), note == null ? "" : note, now);
    }

    public List<FavorEvent> events(String entityId, UUID player) throws SQLException {
        return db.query("SELECT kind, weight, created_at FROM favor_events WHERE entity_id=? AND player_id=? ORDER BY created_at DESC LIMIT 500",
                rs -> new FavorEvent(FavorKind.valueOf(rs.getString(1)), rs.getDouble(2), rs.getLong(3)), entityId, player.toString());
    }

    public int score(DivineProfile profile, UUID player, long now) throws SQLException {
        return FavorabilityCalculator.score(profile, events(profile.id(), player), now);
    }

    public int count(String entityId, UUID player, FavorKind kind) throws SQLException {
        return db.query("SELECT COUNT(*) FROM favor_events WHERE entity_id=? AND player_id=? AND kind=?",
                rs -> rs.getInt(1), entityId, player.toString(), kind.name()).get(0);
    }
}
