package com.aetherium.divinidades.ai;

import com.aetherium.divinidades.emotions.Mood;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class LocalLineGeneratorTest {
    @Test void styleDependsOnPersonality() {
        assertEquals(LocalLineGenerator.Style.PROUD, LocalLineGenerator.styleOf(
                Profiles.make("orgulloso", DivineCategory.GOD, "", List.of(), Profiles.traits(Trait.PRIDE, 90), 0)));
        assertEquals(LocalLineGenerator.Style.CURIOUS, LocalLineGenerator.styleOf(
                Profiles.make("curiosa", DivineCategory.CONSTELLATION, "", List.of(), Profiles.traits(Trait.CURIOSITY, 90), 0)));
        assertEquals(LocalLineGenerator.Style.NOSTALGIC, LocalLineGenerator.styleOf(
                Profiles.make("olvidado", DivineCategory.FORGOTTEN_GOD, "", List.of(), Map.of(), 0)));
        assertEquals(LocalLineGenerator.Style.MOCKING, LocalLineGenerator.styleOf(
                Profiles.make("burlon", DivineCategory.DEMON_GOD, "", List.of(), Profiles.traits(Trait.HUMOR, 80, Trait.EMPATHY, 10), 0)));
    }

    @Test void alwaysMentionsTheRealTopic() {
        for (long seed = 0; seed < 10; seed++) {
            String line = LocalLineGenerator.line(Profiles.plain("x1"), Mood.CALM, "lo que hizo Marta", new Random(seed));
            assertTrue(line.contains("lo que hizo Marta"), line);
        }
    }
}
