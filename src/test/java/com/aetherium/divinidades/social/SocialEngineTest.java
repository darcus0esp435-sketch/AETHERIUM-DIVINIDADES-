package com.aetherium.divinidades.social;

import com.aetherium.divinidades.ai.AiHolder;
import com.aetherium.divinidades.awareness.DivineAwareness;
import com.aetherium.divinidades.awareness.InterestTracker;
import com.aetherium.divinidades.awareness.Observation;
import com.aetherium.divinidades.awareness.ObservationListener;
import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.brain.DecisionEngine;
import com.aetherium.divinidades.emotions.EmotionService;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.relationships.SocialGraph;
import com.aetherium.divinidades.state.AutonomyControl;
import com.aetherium.divinidades.state.DivineStateStore;
import com.aetherium.divinidades.support.Db;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class SocialEngineTest {
    static final class AlwaysNotice extends Random {
        @Override public int nextInt(int bound) { return 0; }
    }

    @TempDir Path dir;
    DivineMemoryStore store;
    DivineStateStore state;
    DivineIdentityRegistry registry;
    DivineAwareness awareness;
    ChatStore chat;
    SocialGraph graph;
    AutonomyControl autonomy;
    SocialEngine engine;
    final List<ObservationListener.Observed> reinforcements = new ArrayList<>();

    @BeforeEach void open() throws Exception {
        store = Db.open(dir);
        state = new DivineStateStore(store);
        registry = new DivineIdentityRegistry();
        var talkative = Profiles.traits(Trait.CURIOSITY, 90, Trait.HUMOR, 70, Trait.PATIENCE, 10, Trait.PRIDE, 10, Trait.CONFIDENCE, 90);
        registry.register(Profiles.make("aelyra", DivineCategory.GODDESS, "guerra", List.of("mundos"), talkative, 1000));
        registry.register(Profiles.make("zephyr", DivineCategory.CONSTELLATION, "guerra", List.of("mundos"), talkative, 1000));
        autonomy = new AutonomyControl(state);
        var emotions = new EmotionService(state, 3_600_000L);
        awareness = new DivineAwareness(store, registry, new InterestTracker(state, 1.0), emotions, id -> true, new AlwaysNotice(), Logger.getLogger("test"));
        awareness.addListener(reinforcements::add);
        chat = new ChatStore(store);
        graph = new SocialGraph(state);
        engine = new SocialEngine(store, chat, state, registry, new DecisionEngine(), emotions, graph, awareness, autonomy,
                id -> true, new AiHolder(null), () -> true, null, new Random(7),
                new SocialEngine.Config(2, 0, 1, 2, 3, 4, 1, 280), Logger.getLogger("test"));
    }

    @AfterEach void close() throws Exception { store.close(); }

    private void runTicks(long base, int count) {
        for (int i = 0; i < count; i++) engine.tick(base + i * 10_000L);
    }

    @Test void divinitiesTalkAboutRealEventsAndRememberIt() throws Exception {
        UUID player = UUID.randomUUID();
        awareness.observe(new Observation(player, "Marta", ObservationType.BOSS_DEFEATED, "Dragón", 8, System.currentTimeMillis()));
        reinforcements.clear();

        runTicks(System.currentTimeMillis() + 60_000L, 60);

        List<ChatStore.Message> messages = chat.recentPublic(50);
        assertTrue(messages.size() >= 3, "mensajes: " + messages.size());
        assertTrue(messages.stream().anyMatch(m -> m.text().contains("Marta")), "la conversación debe mencionar el hecho real");
        assertTrue(store.history("aelyra", 100).stream().anyMatch(e -> e.kind().equals("CONVERSATION")));
        assertTrue(graph.know("aelyra", "zephyr"));
        // El hecho comentado deja de estar pendiente y provoca interés real en el jugador.
        assertTrue(awareness.unsharedFacts("aelyra", 10).stream().noneMatch(o -> o.playerName().equals("Marta"))
                || awareness.unsharedFacts("zephyr", 10).stream().noneMatch(o -> o.playerName().equals("Marta")));
        assertFalse(reinforcements.isEmpty());
        assertTrue(reinforcements.get(0).observation().detail().startsWith(DivineAwareness.CHAT_MARK));
    }

    @Test void divinitiesWithAutonomyOffStaySilent() throws Exception {
        autonomy.setAutonomous("aelyra", false, 1);
        autonomy.setAutonomous("zephyr", false, 1);
        runTicks(System.currentTimeMillis() + 60_000L, 20);
        assertTrue(chat.recentPublic(50).isEmpty());
        assertTrue(chat.open().isEmpty());
    }

    @Test void resettingTasksKeepsIdentityAndMemory() throws Exception {
        store.addEpisode("aelyra", null, "TEST", "recuerdo permanente", 9, 1, null);
        long id = chat.create(Channel.UNIVERSAL, true, "tema", List.of("aelyra", "zephyr"), 3, Long.MAX_VALUE / 2, 1, 0, null, null).length();
        assertTrue(id > 0);
        assertEquals(1, chat.open().size());
        engine.resetTasks("aelyra", 10);
        assertTrue(chat.open().isEmpty());
        assertEquals(1, store.countEpisodes("aelyra"));
        assertTrue(registry.get("aelyra").isPresent());
    }

    @Test void privateConversationsNeverAppearInThePublicChat() throws Exception {
        String publicId = chat.create(Channel.UNIVERSAL, true, "abierto", List.of("aelyra", "zephyr"), 3, 0, 1, 0, null, null);
        String privateId = chat.create(Channel.PRIVATE, false, "secreto", List.of("aelyra", "zephyr"), 3, 0, 1, 0, null, null);
        chat.addMessage(publicId, Channel.UNIVERSAL, true, "aelyra", "hola a todos", 2);
        chat.addMessage(privateId, Channel.PRIVATE, false, "zephyr", "esto es privado", 3);
        List<ChatStore.Message> visible = chat.recentPublic(50);
        assertEquals(1, visible.size());
        assertEquals("hola a todos", visible.get(0).text());
        assertEquals(1, chat.recentInConversation(privateId, 10).size());
    }
}
