package com.aetherium.divinidades.memory;

import com.aetherium.divinidades.social.Channel;
import com.aetherium.divinidades.social.ChatStore;
import com.aetherium.divinidades.support.Db;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MaintenanceTest {
    @TempDir Path dir;
    DivineMemoryStore store;

    @BeforeEach void open() throws Exception { store = Db.open(dir); }
    @AfterEach void close() throws Exception { store.close(); }

    @Test void oldClosedTranscriptsArePrunedButOpenOnesAndMemoryStay() throws Exception {
        ChatStore chat = new ChatStore(store);
        String oldClosed = chat.create(Channel.UNIVERSAL, true, "viejo", List.of("aa", "bb"), 3, 0, 100, 0, null, null);
        chat.addMessage(oldClosed, Channel.UNIVERSAL, true, "aa", "mensaje antiguo", 200);
        chat.close(oldClosed, 300);
        String open = chat.create(Channel.UNIVERSAL, true, "abierto", List.of("aa", "bb"), 3, 0, 100, 0, null, null);
        chat.addMessage(open, Channel.UNIVERSAL, true, "bb", "mensaje abierto", 250);
        store.addEpisode("aa", "bb", "CONVERSATION", "Conversé con Bb sobre viejo", 3, 300, null);

        assertEquals(1, chat.pruneClosedBefore(1000));
        List<ChatStore.Message> remaining = chat.recentPublic(10);
        assertEquals(1, remaining.size());
        assertEquals("mensaje abierto", remaining.get(0).text());
        assertEquals(1, chat.open().size());
        assertEquals(1, store.countEpisodes("aa"));
    }

    @Test void autoBackupCreatesOneFilePerDayAndRotatesOnlyItsOwnFiles() throws Exception {
        store.addEpisode("aa", null, "TEST", "algo", 5, 1, null);
        File backups = dir.resolve("backups").toFile();
        backups.mkdirs();
        for (String name : List.of("auto-20200101-000000.db", "auto-20200102-000000.db", "auto-20200103-000000.db")) {
            File old = new File(backups, name);
            Files.writeString(old.toPath(), "viejo");
            old.setLastModified(0);
        }
        File manual = new File(backups, "manual-importante.db");
        Files.writeString(manual.toPath(), "mio");

        long now = System.currentTimeMillis();
        Optional<File> created = AutoBackup.run(store, backups, 2, now);
        assertTrue(created.isPresent());
        assertTrue(created.get().isFile());
        assertTrue(manual.exists());
        assertTrue(new File(backups, "auto-20200103-000000.db").exists());
        assertFalse(new File(backups, "auto-20200101-000000.db").exists());
        assertFalse(new File(backups, "auto-20200102-000000.db").exists());
        assertTrue(AutoBackup.run(store, backups, 2, now).isEmpty());
    }
}
