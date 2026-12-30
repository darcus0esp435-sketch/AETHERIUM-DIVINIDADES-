package com.aetherium.divinidades.support;

import com.aetherium.divinidades.memory.DivineMemoryStore;

import java.nio.file.Path;
import java.sql.SQLException;

public final class Db {
    private Db() {}
    public static DivineMemoryStore open(Path dir) throws SQLException { return DivineMemoryStore.open(dir.resolve("test.db").toFile()); }
}
