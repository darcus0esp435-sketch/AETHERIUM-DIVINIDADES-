package com.aetherium.divinidades.awareness;

import com.aetherium.divinidades.emotions.EmotionService;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.memory.DivineMemoryStore;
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

class AwarenessTest {
    /** Random que siempre "acierta" la tirada de atención, para pruebas deterministas. */
    static final class AlwaysNotice extends Random {
        @Override public int nextInt(int bound) { return 0; }
    }

    @TempDir Path dir;
    DivineMemoryStore store;
    DivineStateStore state;
    DivineIdentityRegistry registry;
    InterestTracker interest;
    final List<ObservationListener.Observed> seen = new ArrayList<>();

    DivineAwareness build(boolean active) throws Exception {
        DivineAwareness a = new DivineAwareness(store, registry, interest, new EmotionService(state, 3_600_000L),
                id -> active, new AlwaysNotice(), Logger.getLogger("test"));
        a.addListener(seen::add);
        return a;
    }

    @BeforeEach void open() throws Exception {
        store = Db.open(dir);
        state = new DivineStateStore(store);
        interest = new InterestTracker(state, 10.0);
        registry = new DivineIdentityRegistry();
        registry.register(Profiles.make("guerrera", DivineCategory.GODDESS, "guerra", List.of("combate"),
                Profiles.traits(Trait.CONFIDENCE, 90, Trait.CURIOSITY, 90, Trait.PRIDE, 50), 1000));
    }

    @AfterEach void close() throws Exception { store.close(); }

    @Test void divinityNoticesWhatMatchesItsDomain() throws Exception {
        UUID player = UUID.randomUUID();
        DivineAwareness awareness = build(true);
        awareness.observe(new Observation(player, "Marta", ObservationType.BOSS_DEFEATED, "Dragón", 8, 1000));
        assertEquals(1, seen.size());
        assertTrue(seen.get(0).level().atLeast(InterestLevel.CURIOSITY));
        assertTrue(interest.score("guerrera", player, 1000) > 0);
        assertEquals(1, awareness.recent("guerrera", 10).size());
        assertEquals(1, awareness.unsharedFacts("guerrera", 10).size());
        assertTrue(store.recent("guerrera", 10).stream().anyMatch(e -> e.kind().equals("OBSERVATION")));
    }

    @Test void inactiveDivinitiesIgnoreEverything() throws Exception {
        build(false).observe(new Observation(UUID.randomUUID(), "Marta", ObservationType.BOSS_DEFEATED, "", 8, 1000));
        assertTrue(seen.isEmpty());
    }

    @Test void ordinaryEventsDoNotAttractAttention() throws Exception {
        registry.register(Profiles.make("serena", DivineCategory.GODDESS, "poesía", List.of(), Profiles.traits(Trait.PRIDE, 90, Trait.CURIOSITY, 10), 100));
        DivineAwareness awareness = build(true);
        awareness.observe(new Observation(UUID.randomUUID(), "Marta", ObservationType.EXPLORED_WORLD, "", 1, 1000));
        assertTrue(seen.stream().noneMatch(o -> o.profile().id().equals("serena")));
    }

    @Test void reinforceFromChatNotifiesWithTheChatMark() throws Exception {
        UUID player = UUID.randomUUID();
        DivineAwareness awareness = build(true);
        DivineProfile p = registry.get("guerrera").orElseThrow();
        awareness.reinforce(p, player, "Marta", ObservationType.FEAT, 5, 20, 1000);
        assertEquals(1, seen.size());
        assertTrue(seen.get(0).observation().detail().startsWith(DivineAwareness.CHAT_MARK));
        assertEquals(20, interest.score("guerrera", player, 1000));
    }

    @Test void interestFadesButNeverBelowZero() throws Exception {
        UUID player = UUID.randomUUID();
        interest.add("guerrera", player, 50, 0);
        assertEquals(40, interest.score("guerrera", player, 86_400_000L));
        assertEquals(0, interest.score("guerrera", player, 86_400_000L * 30));
    }

    @Test void levelsDependOnPersonality() {
        DivineProfile neutral = Profiles.plain("neutro");
        assertEquals(InterestLevel.UNAWARE, InterestTracker.levelFor(neutral, 0, false));
        assertEquals(InterestLevel.CURIOSITY, InterestTracker.levelFor(neutral, 1, false));
        assertEquals(InterestLevel.OCCASIONAL_OBSERVATION, InterestTracker.levelFor(neutral, 10, false));
        assertEquals(InterestLevel.INTEREST, InterestTracker.levelFor(neutral, 25, false));
        assertEquals(InterestLevel.HIGH_INTEREST, InterestTracker.levelFor(neutral, 45, false));
        assertEquals(InterestLevel.FASCINATION, InterestTracker.levelFor(neutral, 65, false));
        assertEquals(InterestLevel.FASCINATION, InterestTracker.levelFor(neutral, 90, false));
        assertEquals(InterestLevel.SPECIAL_BOND, InterestTracker.levelFor(neutral, 90, true));
        DivineProfile proud = Profiles.make("orgulloso", DivineCategory.GOD, "", List.of(), Profiles.traits(Trait.PRIDE, 90, Trait.CURIOSITY, 10), 0);
        DivineProfile curious = Profiles.make("curiosa", DivineCategory.GOD, "", List.of(), Profiles.traits(Trait.PRIDE, 10, Trait.CURIOSITY, 90), 0);
        assertEquals(InterestLevel.OCCASIONAL_OBSERVATION, InterestTracker.levelFor(proud, 25, false));
        assertEquals(InterestLevel.INTEREST, InterestTracker.levelFor(curious, 20, false));
    }

    @Test void affinityFollowsDomainAndTemperament() {
        DivineProfile war = Profiles.make("guerra1", DivineCategory.GOD, "guerra", List.of(), Profiles.traits(Trait.CONFIDENCE, 80), 0);
        DivineProfile poet = Profiles.make("poeta1", DivineCategory.GOD, "poesía", List.of(), Profiles.traits(Trait.CONFIDENCE, 80), 0);
        assertTrue(DomainAffinity.affinity(war, ObservationType.BOSS_DEFEATED) > DomainAffinity.affinity(poet, ObservationType.BOSS_DEFEATED));
        DivineProfile demon = Profiles.make("demonio1", DivineCategory.DEMON_GOD, "", List.of(), Profiles.traits(Trait.HUMOR, 60), 0);
        DivineProfile angel = Profiles.make("angel1", DivineCategory.GOD, "", List.of(), Profiles.traits(Trait.HUMOR, 60), 0);
        assertTrue(DomainAffinity.affinity(demon, ObservationType.REPEATED_DEFEAT) > DomainAffinity.affinity(angel, ObservationType.REPEATED_DEFEAT));
    }
}
