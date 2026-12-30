package com.aetherium.divinidades.brain;

import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.state.DivineStateStore;

import java.sql.SQLException;
import java.util.List;

/** Objetivos de cada divinidad: los iniciales salen de su perfil y se pueden cumplir, añadir o cambiar con el tiempo. */
public final class GoalService {
    public record Goal(long id, String entityId, String text, boolean longTerm, String status, long createdAt, long completedAt) {}

    private final DivineMemoryStore db;
    private final DivineStateStore state;

    public GoalService(DivineMemoryStore db, DivineStateStore state) throws SQLException {
        this.db = db;
        this.state = state;
        db.update("CREATE TABLE IF NOT EXISTS goals(id INTEGER PRIMARY KEY AUTOINCREMENT, entity_id TEXT NOT NULL, text TEXT NOT NULL, "
                + "long_term INTEGER NOT NULL, status TEXT NOT NULL, created_at INTEGER NOT NULL, completed_at INTEGER NOT NULL DEFAULT 0)");
    }

    /** Copia una sola vez los objetivos del perfil a la base de datos (a largo plazo). */
    public void seed(DivineProfile profile, long now) throws SQLException {
        if (state.getBoolean(profile.id(), "goals.seeded", false)) return;
        db.transaction(() -> {
            for (String g : profile.goals()) {
                db.update("INSERT INTO goals(entity_id, text, long_term, status, created_at) VALUES(?,?,1,'ACTIVE',?)", profile.id(), g, now);
            }
            state.putBoolean(profile.id(), "goals.seeded", true, now);
            return null;
        });
    }

    public long add(String entityId, String text, boolean longTerm, long now) throws SQLException {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("El objetivo no puede estar vacío.");
        return db.transaction(() -> {
            db.update("INSERT INTO goals(entity_id, text, long_term, status, created_at) VALUES(?,?,?,'ACTIVE',?)", entityId, text.trim(), longTerm, now);
            return db.query("SELECT last_insert_rowid()", rs -> rs.getLong(1)).get(0);
        });
    }

    public boolean complete(long id, long now) throws SQLException {
        return db.update("UPDATE goals SET status='DONE', completed_at=? WHERE id=? AND status='ACTIVE'", now, id) == 1;
    }

    public List<Goal> list(String entityId) throws SQLException {
        return db.query("SELECT id, entity_id, text, long_term, status, created_at, completed_at FROM goals WHERE entity_id=? ORDER BY status, created_at",
                rs -> new Goal(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4) != 0, rs.getString(5), rs.getLong(6), rs.getLong(7)), entityId);
    }
}
