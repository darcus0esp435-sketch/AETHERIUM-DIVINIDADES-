package com.aetherium.divinidades.emotions;

import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EmotionalStateTest {
    @Test void adjustClampsToRange() {
        EmotionalState s = EmotionalState.calm(0).adjust(Map.of(Mood.JOY, 150), 0);
        assertEquals(100, s.level(Mood.JOY));
        assertEquals(Mood.JOY, s.dominant());
    }

    @Test void emotionsFadeWithTimeBackToCalm() {
        EmotionalState s = EmotionalState.calm(0).adjust(Map.of(Mood.JOY, 60, Mood.AMUSED, 30), 0);
        EmotionalState half = s.decayedTo(1000, 1000);
        assertEquals(30, half.level(Mood.JOY));
        assertEquals(Mood.JOY, half.dominant());
        assertEquals(Mood.CALM, s.decayedTo(4000, 1000).dominant());
    }

    @Test void sameSceneAffectsEachDivinityDifferently() {
        var gentle = Profiles.make("amable", DivineCategory.GODDESS, "", List.of(), Profiles.traits(Trait.EMPATHY, 90, Trait.HUMOR, 20), 0);
        var mocking = Profiles.make("burlon", DivineCategory.DEMON_GOD, "", List.of(), Profiles.traits(Trait.EMPATHY, 10, Trait.HUMOR, 90), 0);
        Map<Mood, Integer> g = EmotionRules.reactionTo(gentle, ObservationType.REPEATED_DEFEAT, 8);
        Map<Mood, Integer> m = EmotionRules.reactionTo(mocking, ObservationType.REPEATED_DEFEAT, 8);
        assertTrue(m.getOrDefault(Mood.AMUSED, 0) > g.getOrDefault(Mood.AMUSED, 0));
        assertTrue(g.getOrDefault(Mood.SAD, 0) > m.getOrDefault(Mood.SAD, 0));
    }
}
