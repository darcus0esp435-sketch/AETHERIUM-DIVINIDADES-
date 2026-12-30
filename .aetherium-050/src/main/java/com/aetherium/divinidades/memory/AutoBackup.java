package com.aetherium.divinidades.memory;

import java.io.File;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Optional;

/** Respaldo automático diario de la base de datos, con rotación. Solo rota sus propios archivos (auto-*.db); nunca toca la memoria viva. */
public final class AutoBackup {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);
    private static final long MIN_GAP_MILLIS = 20L * 3_600_000L;

    private AutoBackup() {}

    /** Crea un respaldo si no hay uno reciente y conserva solo los `keep` más nuevos. Devuelve el archivo creado, si lo hubo. */
    public static Optional<File> run(DivineMemoryStore store, File dir, int keep, long now) throws SQLException {
        dir.mkdirs();
        long newest = 0;
        File[] existing = list(dir);
        for (File f : existing) newest = Math.max(newest, f.lastModified());
        Optional<File> created = Optional.empty();
        if (now - newest >= MIN_GAP_MILLIS) {
            File target = new File(dir, "auto-" + STAMP.format(Instant.ofEpochMilli(now)) + ".db");
            if (!target.exists()) { store.backupTo(target); created = Optional.of(target); }
        }
        File[] all = list(dir);
        Arrays.sort(all, (a, b) -> b.getName().compareTo(a.getName())); // los nombres llevan la fecha: más nuevo primero
        for (int i = Math.max(1, keep); i < all.length; i++) all[i].delete();
        return created;
    }

    private static File[] list(File dir) {
        File[] files = dir.listFiles((d, name) -> name.startsWith("auto-") && name.endsWith(".db"));
        return files == null ? new File[0] : files;
    }
}
