package com.aetherium.divinidades.memory;

import com.aetherium.divinidades.DivinityRelationshipService.MemoryEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DivineMemoryStoreTest {
    @TempDir Path dir;
    private DivineMemoryStore store;

    @BeforeEach void open() throws Exception { store = DivineMemoryStore.open(dir.resolve("memory.db").toFile()); }
    @AfterEach void close() throws Exception { store.close(); }

    @Test void storesAndReturnsRecentEpisodesNewestFirst() throws Exception {
        store.addEpisode("dios_x", "p1", "TALK", "primero", 3, 1000, null);
        store.addEpisode("dios_x", "p1", "TALK", "segundo", 3, 2000, null);
        List<DivineMemoryStore.Episode> recent = store.recent("dios_x", 10);
        assertEquals(2, recent.size());
        assertEquals("segundo", recent.get(0).summary());
        assertEquals(2, store.countEpisodes("dios_x"));
    }

    @Test void duplicateSourceRefIsIgnored() throws Exception {
        assertTrue(store.addEpisode("dios_x", "p1", "TALK", "uno", 3, 1000, "ref-1"));
        assertFalse(store.addEpisode("dios_x", "p1", "TALK", "uno", 3, 1000, "ref-1"));
        assertEquals(1, store.countEpisodes("dios_x"));
    }

    @Test void importanceIsClampedAndInvalidInputRejected() throws Exception {
        store.addEpisode("dios_x", null, "TALK", "texto", 99, 1, null);
        assertEquals(10, store.recent("dios_x", 1).get(0).importance());
        assertThrows(IllegalArgumentException.class, () -> store.addEpisode(" ", null, "TALK", "t", 1, 1, null));
    }

    @Test void consolidationSummarizesMinorOldMemoriesAndKeepsOriginals() throws Exception {
        for (int i = 0; i < 25; i++) store.addEpisode("dios_x", "p1", "TALK", "charla " + i, 3, 1000L + i, null);
        store.addEpisode("dios_x", "p1", "PACT", "pacto importante", 9, 1500, null);
        store.addEpisode("dios_x", "p1", "TALK", "reciente", 3, 9_000_000, null);

        Optional<DivineMemoryStore.Summary> summary = store.consolidate("dios_x", 1_000_000, 7, 20, 10_000_000);
        assertTrue(summary.isPresent());
        assertEquals(25, summary.get().episodeCount());
        assertTrue(summary.get().text().contains("TALK ×25"));

        List<DivineMemoryStore.Episode> recent = store.recent("dios_x", 100);
        assertEquals(2, recent.size());
        assertEquals(27, store.history("dios_x", 100).size());
        assertEquals(27, store.countEpisodes("dios_x"));
        assertEquals(1, store.summaries("dios_x", 5).size());
    }

    @Test void consolidationDoesNothingBelowTheMinimum() throws Exception {
        for (int i = 0; i < 5; i++) store.addEpisode("dios_x", "p1", "TALK", "charla " + i, 3, 1000L + i, null);
        assertTrue(store.consolidate("dios_x", 1_000_000, 7, 20, 2_000_000).isEmpty());
        assertEquals(5, store.recent("dios_x", 100).size());
    }

    @Test void backupAndRestoreRoundTrip() throws Exception {
        store.addEpisode("dios_x", "p1", "TALK", "uno", 3, 1, null);
        store.addEpisode("dios_x", "p1", "TALK", "dos", 3, 2, null);
        File backup = dir.resolve("backups/b1.db").toFile();
        store.backupTo(backup);
        assertTrue(backup.isFile());
        assertThrows(IllegalArgumentException.class, () -> store.backupTo(backup));

        store.addEpisode("dios_x", "p1", "TALK", "tres", 3, 3, null);
        assertEquals(3, store.countEpisodes("dios_x"));

        File pre = dir.resolve("backups/pre.db").toFile();
        store.restoreFrom(backup, pre);
        assertEquals(2, store.countEpisodes("dios_x"));
        assertTrue(pre.isFile());
    }

    @Test void restoreRejectsInvalidBackup() throws Exception {
        File bogus = dir.resolve("bogus.db").toFile();
        java.nio.file.Files.writeString(bogus.toPath(), "esto no es sqlite");
        store.addEpisode("dios_x", "p1", "TALK", "uno", 3, 1, null);
        assertThrows(Exception.class, () -> store.restoreFrom(bogus, dir.resolve("pre2.db").toFile()));
        assertEquals(1, store.countEpisodes("dios_x"));
    }

    @Test void legacyImportIsIdempotent() throws Exception {
        UUID player = UUID.randomUUID();
        MemoryEvent a = new MemoryEvent("e1", "dios_x", player, "RIFT_CONTRIBUTION", 100L, Map.of("rift_id", "r1", "points", "5"));
        MemoryEvent b = new MemoryEvent("e2", "dios_x", player, "PORTAL_TRAVEL", 200L, Map.of());
        assertEquals(2, RelationshipMemoryBridge.importAll(store, List.of(a, b)));
        assertEquals(0, RelationshipMemoryBridge.importAll(store, List.of(a, b)));
        assertEquals(2, store.countEpisodes("dios_x"));
        assertEquals(5, store.history("dios_x", 10).stream().filter(e -> e.kind().equals("RIFT_CONTRIBUTION")).findFirst().get().importance());
        assertTrue(store.history("dios_x", 10).stream().anyMatch(e -> e.summary().contains("points=5")));
    }
}
