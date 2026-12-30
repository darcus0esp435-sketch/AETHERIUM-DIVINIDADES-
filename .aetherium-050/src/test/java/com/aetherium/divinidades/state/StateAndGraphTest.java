package com.aetherium.divinidades.state;

import com.aetherium.divinidades.brain.GoalService;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.relationships.SocialFeeling;
import com.aetherium.divinidades.relationships.SocialGraph;
import com.aetherium.divinidades.support.Db;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StateAndGraphTest {
    @TempDir Path dir;
    DivineMemoryStore store;
    DivineStateStore state;

    @BeforeEach void open() throws Exception { store = Db.open(dir); state = new DivineStateStore(store); }
    @AfterEach void close() throws Exception { store.close(); }

    @Test void storesValuesAndClampsAdjustments() throws Exception {
        state.put("dios_x", "a.b", "hola", 1);
        assertEquals("hola", state.get("dios_x", "a.b").orElseThrow());
        assertEquals(100, state.adjust("dios_x", "n", 150, 0, 100, 1));
        assertEquals(0, state.adjust("dios_x", "n", -500, 0, 100, 2));
        assertEquals(7, state.getLong("dios_x", "no-existe", 7));
    }

    @Test void prefixSearchTreatsUnderscoreAsLiteral() throws Exception {
        state.put("dios_x", "rel.dios_y.TRUST", "5", 1);
        state.put("dios_x", "rel.diosXy.TRUST", "9", 1);
        assertEquals(1, state.withPrefix("dios_x", "rel.dios_y.").size());
    }

    @Test void socialGraphTracksDirectedFeelings() throws Exception {
        SocialGraph graph = new SocialGraph(state);
        assertFalse(graph.know("aa", "bb"));
        graph.adjust("aa", "bb", SocialFeeling.FRIENDSHIP, 30, 1);
        graph.adjust("aa", "bb", SocialFeeling.RIVALRY, 9, 1);
        assertTrue(graph.know("aa", "bb"));
        assertTrue(graph.know("bb", "aa"));
        assertEquals(30, graph.get("aa", "bb", SocialFeeling.FRIENDSHIP));
        assertEquals(0, graph.get("bb", "aa", SocialFeeling.FRIENDSHIP));
        assertEquals(7, graph.affinity("aa", "bb"));
        assertEquals(100, graph.adjust("aa", "bb", SocialFeeling.TRUST, 500, 1));
        assertThrows(IllegalArgumentException.class, () -> graph.adjust("aa", "aa", SocialFeeling.TRUST, 1, 1));
    }

    @Test void goalsAreSeededOnceFromTheProfile() throws Exception {
        GoalService goals = new GoalService(store, state);
        var profile = new com.aetherium.divinidades.identity.DivineProfile("aelyra", "Aelyra",
                com.aetherium.divinidades.identity.DivineCategory.GODDESS, "", java.util.Map.of(), java.util.List.of(),
                java.util.List.of(), java.util.List.of(), java.util.List.of("proteger AETHERIUM", "conocer a Aevian"), 0);
        goals.seed(profile, 1);
        goals.seed(profile, 2);
        assertEquals(2, goals.list("aelyra").size());
        long id = goals.add("aelyra", "visitar un mundo nuevo", false, 3);
        assertTrue(goals.complete(id, 4));
        assertFalse(goals.complete(id, 5));
        assertEquals(3, goals.list("aelyra").size());
        assertNotNull(Profiles.plain("zz"));
    }
}
