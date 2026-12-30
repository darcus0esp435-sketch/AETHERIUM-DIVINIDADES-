package com.aetherium.divinidades.manifest;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.emotions.Mood;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.manifest.ManifestationComposer.Manifestation;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ManifestationTest {
    private static DivineProfile of(String id, DivineCategory c, Map<Trait, Integer> traits) {
        return Profiles.make(id, c, "", List.of(), traits, 0);
    }

    @Test void partialRevelationNamesOnlyTheCategory() {
        DivineProfile p = of("zeta1", DivineCategory.CONSTELLATION, Map.of());
        Manifestation m = ManifestationComposer.compose(p, Tone.INTRIGUED, Revelation.PARTIAL, ObservationType.FEAT);
        assertEquals("«Una constelación parece intrigada por tus acciones».", m.text());
        assertEquals(Icon.INTEREST, m.icon());
    }

    @Test void demonsMockRepeatedDefeats() {
        DivineProfile p = of("demonio1", DivineCategory.DEMON_GOD, Profiles.traits(Trait.HUMOR, 80, Trait.EMPATHY, 10));
        Tone tone = ManifestationComposer.toneFor(p, ObservationType.REPEATED_DEFEAT, InterestLevel.INTEREST, Mood.CALM);
        assertEquals(Tone.MOCKING, tone);
        Manifestation m = ManifestationComposer.compose(p, tone, Revelation.PARTIAL, ObservationType.REPEATED_DEFEAT);
        assertEquals("«Un dios demonio se ríe de tu desafortunada actuación».", m.text());
        assertEquals(Icon.MOCKERY, m.icon());
    }

    @Test void anonymousObservationDoesNotRevealTheEntity() {
        DivineProfile p = of("aelyra", DivineCategory.GODDESS, Map.of());
        Manifestation m = ManifestationComposer.compose(p, Tone.OBSERVING, Revelation.ANONYMOUS, ObservationType.FEAT);
        assertEquals("«Sientes que alguien observa tus pasos».", m.text());
        assertFalse(m.text().contains("Aelyra"));
        DivineProfile demon = of("demonio2", DivineCategory.DEMON_GODDESS, Map.of());
        String text = ManifestationComposer.compose(demon, Tone.OBSERVING, Revelation.ANONYMOUS, ObservationType.FEAT).text();
        assertTrue(text.startsWith("«Una presencia oscura"));
    }

    @Test void identifiedRevelationUsesTheName() {
        DivineProfile p = of("aelyra", DivineCategory.GODDESS, Map.of());
        assertEquals("«La diosa Aelyra te observa con considerable interés».",
                ManifestationComposer.compose(p, Tone.OBSERVING, Revelation.IDENTIFIED, ObservationType.FEAT).text());
        assertEquals(Icon.INVITATION, ManifestationComposer.compose(p, Tone.OBSERVING, Revelation.DIRECT, ObservationType.FEAT).icon());
    }

    @Test void toneFollowsWhatHappened() {
        DivineProfile p = Profiles.plain("neutro");
        assertEquals(Tone.DISPLEASED, ManifestationComposer.toneFor(p, ObservationType.PACT_BETRAYED, InterestLevel.INTEREST, Mood.CALM));
        assertEquals(Tone.AMUSED, ManifestationComposer.toneFor(p, ObservationType.FUNNY_EVENT, InterestLevel.INTEREST, Mood.CALM));
        assertEquals(Tone.RECOGNIZING, ManifestationComposer.toneFor(p, ObservationType.BOSS_DEFEATED, InterestLevel.FASCINATION, Mood.CALM));
    }

    @Test void revelationGrowsWithInterest() {
        DivineProfile p = Profiles.plain("neutro");
        Random r = new Random(1);
        assertEquals(Revelation.ANONYMOUS, RevelationPolicy.choose(p, InterestLevel.CURIOSITY, r));
        assertEquals(Revelation.ANONYMOUS, RevelationPolicy.choose(p, InterestLevel.OCCASIONAL_OBSERVATION, r));
        assertEquals(Revelation.PARTIAL, RevelationPolicy.choose(p, InterestLevel.INTEREST, r));
    }

    @Test void iconsHaveUniqueGlyphsAndPaths() {
        java.util.Set<Character> glyphs = new java.util.HashSet<>();
        for (Icon icon : Icon.values()) {
            assertTrue(glyphs.add(icon.glyph()));
            assertTrue(icon.texturePath().startsWith("gui/divinities/" + icon.folder() + "/"));
        }
        assertEquals(18, Icon.values().length);
        assertEquals("gui/divinities/rewards/ac_coins.png", Icon.AC_COINS.texturePath());
    }

    @Test void gateLimitsFrequencyPerPlayer() {
        NotificationGate gate = new NotificationGate(1000, 2);
        UUID player = UUID.randomUUID();
        assertTrue(gate.tryAcquire(player, 0));
        assertFalse(gate.tryAcquire(player, 500));
        assertTrue(gate.tryAcquire(player, 1500));
        assertFalse(gate.tryAcquire(player, 3000));
        assertTrue(gate.tryAcquire(player, 3_700_000));
        assertTrue(gate.tryAcquire(UUID.randomUUID(), 0));
    }
}
