package com.aetherium.divinidades.state;

import com.aetherium.divinidades.memory.DivineMemoryStore;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Estado clave-valor por entidad (emociones, interés, favorabilidad, banderas...). Persistente en SQLite. */
public final class DivineStateStore {
    private final DivineMemoryStore db;

    public DivineStateStore(DivineMemoryStore db) throws SQLException {
        this.db = db;
        db.update("CREATE TABLE IF NOT EXISTS entity_state(entity_id TEXT NOT NULL, key TEXT NOT NULL, "
                + "value TEXT NOT NULL, updated_at INTEGER NOT NULL, PRIMARY KEY(entity_id, key))");
    }

    public void put(String entityId, String key, String value, long now) throws SQLException {
        db.update("INSERT INTO entity_state(entity_id, key, value, updated_at) VALUES(?,?,?,?) "
                + "ON CONFLICT(entity_id, key) DO UPDATE SET value=excluded.value, updated_at=excluded.updated_at",
                entityId, key, value, now);
    }

    public Optional<String> get(String entityId, String key) throws SQLException {
        return db.query("SELECT value FROM entity_state WHERE entity_id=? AND key=?",
                rs -> rs.getString(1), entityId, key).stream().findFirst();
    }

    public long getLong(String entityId, String key, long fallback) throws SQLException {
        Optional<String> v = get(entityId, key);
        if (v.isEmpty()) return fallback;
        try { return Long.parseLong(v.get()); } catch (NumberFormatException ex) { return fallback; }
    }

    public boolean getBoolean(String entityId, String key, boolean fallback) throws SQLException {
        Optional<String> v = get(entityId, key);
        return v.isEmpty() ? fallback : v.get().equals("true");
    }

    public void putLong(String entityId, String key, long value, long now) throws SQLException { put(entityId, key, Long.toString(value), now); }
    public void putBoolean(String entityId, String key, boolean value, long now) throws SQLException { put(entityId, key, Boolean.toString(value), now); }

    /** Suma delta al valor numérico, lo limita a [min, max] y devuelve el resultado, de forma atómica. */
    public long adjust(String entityId, String key, long delta, long min, long max, long now) throws SQLException {
        return db.transaction(() -> {
            long next = Math.max(min, Math.min(max, getLong(entityId, key, 0L) + delta));
            putLong(entityId, key, next, now);
            return next;
        });
    }

    /** Todas las claves que empiezan por prefix, con su valor. */
    public Map<String, String> withPrefix(String entityId, String prefix) throws SQLException {
        String like = prefix.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        Map<String, String> out = new LinkedHashMap<>();
        for (String[] row : db.query("SELECT key, value FROM entity_state WHERE entity_id=? AND key LIKE ? ESCAPE '\\' ORDER BY key",
                rs -> new String[]{rs.getString(1), rs.getString(2)}, entityId, like)) out.put(row[0], row[1]);
        return out;
    }

    public void remove(String entityId, String key) throws SQLException {
        db.update("DELETE FROM entity_state WHERE entity_id=? AND key=?", entityId, key);
    }
}
