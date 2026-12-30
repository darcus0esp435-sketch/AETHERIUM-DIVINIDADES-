package com.aetherium.divinidades.memory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.*;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Memoria persistente de las divinidades en SQLite (sin dependencias de pago ni servicios externos).
 * Diseño deliberado: no existe ninguna operación de borrado. La consolidación marca recuerdos menores como
 * consolidados y crea un resumen, pero el episodio original se conserva. Así un comando ordinario no puede
 * borrar la memoria permanente de una divinidad.
 */
public final class DivineMemoryStore implements AutoCloseable {
    public record Episode(long id, String entityId, String subjectId, String kind, String summary,
                          int importance, long createdAt, boolean consolidated) {}
    public record Summary(long id, String entityId, String text, long fromTime, long toTime,
                          int episodeCount, long createdAt) {}

    private static final String EPISODE_COLUMNS = "id, entity_id, subject_id, kind, summary, importance, created_at, consolidated";
    private static final int MAX_SUMMARY_CHARS = 2000;

    private final File dbFile;
    private final Object lock = new Object();
    private Connection connection;

    private DivineMemoryStore(File dbFile) { this.dbFile = dbFile; }

    public static DivineMemoryStore open(File dbFile) throws SQLException {
        DivineMemoryStore store = new DivineMemoryStore(Objects.requireNonNull(dbFile));
        store.connect();
        return store;
    }

    private void connect() throws SQLException {
        File parent = dbFile.getAbsoluteFile().getParentFile();
        if (parent != null) parent.mkdirs();
        connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (Statement st = connection.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS meta(key TEXT PRIMARY KEY, value TEXT NOT NULL)");
            st.execute("CREATE TABLE IF NOT EXISTS episodes("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, source_ref TEXT UNIQUE, entity_id TEXT NOT NULL, "
                    + "subject_id TEXT, kind TEXT NOT NULL, summary TEXT NOT NULL, importance INTEGER NOT NULL, "
                    + "created_at INTEGER NOT NULL, consolidated INTEGER NOT NULL DEFAULT 0)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_episodes_entity_time ON episodes(entity_id, created_at)");
            st.execute("CREATE TABLE IF NOT EXISTS summaries("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, entity_id TEXT NOT NULL, text TEXT NOT NULL, "
                    + "from_time INTEGER NOT NULL, to_time INTEGER NOT NULL, episode_count INTEGER NOT NULL, "
                    + "created_at INTEGER NOT NULL)");
            st.execute("INSERT OR IGNORE INTO meta(key, value) VALUES('schema_version', '1')");
        }
    }

    /** Guarda un recuerdo. Devuelve false si ya existía otro con el mismo sourceRef (migración idempotente). */
    public boolean addEpisode(String entityId, String subjectId, String kind, String summary,
                              int importance, long createdAt, String sourceRef) throws SQLException {
        if (entityId == null || entityId.isBlank()) throw new IllegalArgumentException("entityId requerido.");
        if (kind == null || kind.isBlank()) throw new IllegalArgumentException("kind requerido.");
        if (summary == null || summary.isBlank()) throw new IllegalArgumentException("summary requerido.");
        String text = summary.length() > MAX_SUMMARY_CHARS ? summary.substring(0, MAX_SUMMARY_CHARS) : summary;
        int clamped = Math.max(1, Math.min(10, importance));
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT OR IGNORE INTO episodes(source_ref, entity_id, subject_id, kind, summary, importance, created_at) "
                            + "VALUES(?,?,?,?,?,?,?)")) {
                if (sourceRef == null) ps.setNull(1, Types.VARCHAR); else ps.setString(1, sourceRef);
                ps.setString(2, entityId);
                if (subjectId == null) ps.setNull(3, Types.VARCHAR); else ps.setString(3, subjectId);
                ps.setString(4, kind);
                ps.setString(5, text);
                ps.setInt(6, clamped);
                ps.setLong(7, createdAt);
                return ps.executeUpdate() == 1;
            }
        }
    }

    /** Recuerdos recientes no consolidados, del más nuevo al más antiguo. */
    public List<Episode> recent(String entityId, int limit) throws SQLException {
        return queryEpisodes("SELECT " + EPISODE_COLUMNS + " FROM episodes WHERE entity_id=? AND consolidated=0 "
                + "ORDER BY created_at DESC, id DESC LIMIT ?", entityId, limit(limit));
    }

    /** Historial completo, consolidado o no. */
    public List<Episode> history(String entityId, int limit) throws SQLException {
        return queryEpisodes("SELECT " + EPISODE_COLUMNS + " FROM episodes WHERE entity_id=? "
                + "ORDER BY created_at DESC, id DESC LIMIT ?", entityId, limit(limit));
    }

    public List<Episode> aboutSubject(String entityId, String subjectId, int limit) throws SQLException {
        return queryEpisodes("SELECT " + EPISODE_COLUMNS + " FROM episodes WHERE entity_id=? AND subject_id=? "
                + "ORDER BY created_at DESC, id DESC LIMIT ?", entityId, subjectId, limit(limit));
    }

    public List<Episode> important(String entityId, int minImportance, int limit) throws SQLException {
        return queryEpisodes("SELECT " + EPISODE_COLUMNS + " FROM episodes WHERE entity_id=? AND importance>=? "
                + "ORDER BY importance DESC, created_at DESC LIMIT ?", entityId, minImportance, limit(limit));
    }

    public long countEpisodes(String entityId) throws SQLException {
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*) FROM episodes WHERE entity_id=?")) {
                ps.setString(1, entityId);
                try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getLong(1); }
            }
        }
    }

    public long totalEpisodes() throws SQLException {
        synchronized (lock) {
            try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM episodes")) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public List<String> entityIds() throws SQLException {
        synchronized (lock) {
            try (Statement st = connection.createStatement();
                 ResultSet rs = st.executeQuery("SELECT DISTINCT entity_id FROM episodes ORDER BY entity_id")) {
                List<String> out = new ArrayList<>();
                while (rs.next()) out.add(rs.getString(1));
                return out;
            }
        }
    }

    public List<Summary> summaries(String entityId, int limit) throws SQLException {
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT id, entity_id, text, from_time, to_time, episode_count, created_at FROM summaries "
                            + "WHERE entity_id=? ORDER BY created_at DESC, id DESC LIMIT ?")) {
                ps.setString(1, entityId);
                ps.setInt(2, limit(limit));
                try (ResultSet rs = ps.executeQuery()) {
                    List<Summary> out = new ArrayList<>();
                    while (rs.next()) out.add(new Summary(rs.getLong(1), rs.getString(2), rs.getString(3),
                            rs.getLong(4), rs.getLong(5), rs.getInt(6), rs.getLong(7)));
                    return out;
                }
            }
        }
    }

    /**
     * Consolida recuerdos menores antiguos en un resumen local (sin IA). Los recuerdos con importancia igual o
     * superior a keepImportanceAtLeast no se consolidan. Los episodios originales se conservan.
     */
    public Optional<Summary> consolidate(String entityId, long olderThan, int keepImportanceAtLeast,
                                         int minEpisodes, long now) throws SQLException {
        synchronized (lock) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                List<Episode> batch = queryEpisodes("SELECT " + EPISODE_COLUMNS + " FROM episodes "
                        + "WHERE entity_id=? AND consolidated=0 AND created_at<? AND importance<? "
                        + "ORDER BY created_at, id", entityId, olderThan, keepImportanceAtLeast);
                if (batch.isEmpty() || batch.size() < Math.max(1, minEpisodes)) {
                    connection.rollback();
                    return Optional.empty();
                }
                long from = batch.get(0).createdAt();
                long to = batch.get(batch.size() - 1).createdAt();
                String text = buildSummaryText(batch, from, to);
                long summaryId;
                try (PreparedStatement ps = connection.prepareStatement(
                        "INSERT INTO summaries(entity_id, text, from_time, to_time, episode_count, created_at) VALUES(?,?,?,?,?,?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, entityId);
                    ps.setString(2, text);
                    ps.setLong(3, from);
                    ps.setLong(4, to);
                    ps.setInt(5, batch.size());
                    ps.setLong(6, now);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) { keys.next(); summaryId = keys.getLong(1); }
                }
                try (PreparedStatement ps = connection.prepareStatement("UPDATE episodes SET consolidated=1 WHERE id=?")) {
                    for (Episode e : batch) { ps.setLong(1, e.id()); ps.addBatch(); }
                    ps.executeBatch();
                }
                connection.commit();
                return Optional.of(new Summary(summaryId, entityId, text, from, to, batch.size(), now));
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        }
    }

    /** Copia consistente de toda la base de datos. El archivo de destino no debe existir. */
    public File backupTo(File target) throws SQLException {
        Objects.requireNonNull(target);
        if (target.exists()) throw new IllegalArgumentException("El respaldo ya existe: " + target.getName());
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent != null) parent.mkdirs();
        synchronized (lock) {
            try (Statement st = connection.createStatement()) {
                st.execute("VACUUM INTO '" + target.getAbsolutePath().replace("'", "''") + "'");
            }
        }
        return target;
    }

    /** Restaura un respaldo válido. Antes guarda una copia de seguridad del estado actual en preRestoreCopy. */
    public void restoreFrom(File backup, File preRestoreCopy) throws SQLException, IOException {
        Objects.requireNonNull(backup);
        if (!backup.isFile()) throw new IllegalArgumentException("No existe el respaldo: " + backup.getName());
        if (backup.getAbsoluteFile().equals(dbFile.getAbsoluteFile()))
            throw new IllegalArgumentException("El respaldo no puede ser la base de datos activa.");
        try (Connection check = DriverManager.getConnection("jdbc:sqlite:" + backup.getAbsolutePath());
             Statement st = check.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM episodes")) {
            rs.next();
        }
        synchronized (lock) {
            backupTo(preRestoreCopy);
            connection.close();
            try {
                Files.copy(backup.toPath(), dbFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } finally {
                connect();
            }
        }
    }

    // ---- Acceso SQL genérico para los demás módulos (comparten una sola conexión y un solo bloqueo) ----

    @FunctionalInterface public interface RowMapper<T> { T map(ResultSet rs) throws SQLException; }
    @FunctionalInterface public interface SqlWork<T> { T run() throws SQLException; }

    /** INSERT/UPDATE/CREATE. Devuelve las filas afectadas. */
    public int update(String sql, Object... params) throws SQLException {
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                bind(ps, params);
                return ps.executeUpdate();
            }
        }
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                bind(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    List<T> out = new ArrayList<>();
                    while (rs.next()) out.add(mapper.map(rs));
                    return out;
                }
            }
        }
    }

    /** Ejecuta varias operaciones de forma atómica. Si algo falla, no se aplica nada. */
    public <T> T transaction(SqlWork<T> work) throws SQLException {
        synchronized (lock) {
            boolean previous = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                T result = work.run();
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(previous);
            }
        }
    }

    private static void bind(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            if (p == null) ps.setNull(i + 1, Types.VARCHAR);
            else if (p instanceof Long l) ps.setLong(i + 1, l);
            else if (p instanceof Integer n) ps.setInt(i + 1, n);
            else if (p instanceof Double d) ps.setDouble(i + 1, d);
            else if (p instanceof Boolean b) ps.setInt(i + 1, b ? 1 : 0);
            else if (p instanceof String str) ps.setString(i + 1, str);
            else throw new IllegalArgumentException("Parámetro SQL no soportado: " + p);
        }
    }

    @Override
    public void close() throws SQLException {
        synchronized (lock) {
            if (connection != null && !connection.isClosed()) connection.close();
        }
    }

    private static int limit(int requested) { return Math.max(1, Math.min(500, requested)); }

    private List<Episode> queryEpisodes(String sql, Object... params) throws SQLException {
        synchronized (lock) {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                bind(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    List<Episode> out = new ArrayList<>();
                    while (rs.next()) out.add(new Episode(rs.getLong("id"), rs.getString("entity_id"),
                            rs.getString("subject_id"), rs.getString("kind"), rs.getString("summary"),
                            rs.getInt("importance"), rs.getLong("created_at"), rs.getInt("consolidated") != 0));
                    return out;
                }
            }
        }
    }

    private static String buildSummaryText(List<Episode> batch, long from, long to) {
        Map<String, Integer> kinds = new TreeMap<>();
        Map<String, Integer> subjects = new HashMap<>();
        for (Episode e : batch) {
            kinds.merge(e.kind(), 1, Integer::sum);
            if (e.subjectId() != null) subjects.merge(e.subjectId(), 1, Integer::sum);
        }
        StringBuilder sb = new StringBuilder("Entre ").append(day(from)).append(" y ").append(day(to))
                .append(" se consolidaron ").append(batch.size()).append(" recuerdos menores (");
        boolean first = true;
        for (Map.Entry<String, Integer> k : kinds.entrySet()) {
            if (!first) sb.append(", ");
            sb.append(k.getKey()).append(" ×").append(k.getValue());
            first = false;
        }
        sb.append(")");
        if (!subjects.isEmpty()) {
            List<Map.Entry<String, Integer>> ranked = new ArrayList<>(subjects.entrySet());
            ranked.sort((a, b) -> {
                int c = Integer.compare(b.getValue(), a.getValue());
                return c != 0 ? c : a.getKey().compareTo(b.getKey());
            });
            sb.append(". Presentes con más frecuencia: ");
            for (int i = 0; i < Math.min(5, ranked.size()); i++) {
                if (i > 0) sb.append(", ");
                sb.append(ranked.get(i).getKey()).append(" ×").append(ranked.get(i).getValue());
            }
        }
        return sb.append('.').toString();
    }

    private static String day(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString();
    }
}
