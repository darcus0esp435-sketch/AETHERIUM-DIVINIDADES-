package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.bonds.FavorabilityCalculator.FavorEvent;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FavorabilityTest {
    private static final long DAY = 86_400_000L;
    private final DivineProfile neutral = Profiles.plain("neutro");

    private static List<FavorEvent> events(FavorKind kind, int n, long at) {
        List<FavorEvent> list = new ArrayList<>();
        for (int i = 0; i < n; i++) list.add(new FavorEvent(kind, 1.0, at));
        return list;
    }

    @Test void repeatingTheSameActionHasDiminishingReturns() {
        int one = FavorabilityCalculator.score(neutral, events(FavorKind.PACT_KEPT, 1, 0), 0);
        int five = FavorabilityCalculator.score(neutral, events(FavorKind.PACT_KEPT, 5, 0), 0);
        assertTrue(five > one);
        assertTrue(five < 5 * one);
    }

    @Test void betrayalWeighsMoreThanKeepingAPromise() {
        int kept = FavorabilityCalculator.score(neutral, events(FavorKind.PACT_KEPT, 1, 0), 0);
        int broken = FavorabilityCalculator.score(neutral, events(FavorKind.PACT_BROKEN, 1, 0), 0);
        assertTrue(kept > 0);
        assertTrue(broken < 0);
        assertTrue(-broken > kept);
    }

    @Test void oldDeedsFade() {
        int fresh = FavorabilityCalculator.score(neutral, events(FavorKind.PACT_KEPT, 1, 0), 0);
        int old = FavorabilityCalculator.score(neutral, events(FavorKind.PACT_KEPT, 1, 0), 180 * DAY);
        assertTrue(old < fresh);
        assertTrue(old >= 0);
    }

    @Test void personalityChangesWhatMatters() {
        DivineProfile proud = Profiles.make("orgulloso", DivineCategory.GOD, "", List.of(), Profiles.traits(Trait.PRIDE, 100), 0);
        DivineProfile humble = Profiles.make("humilde", DivineCategory.GOD, "", List.of(), Profiles.traits(Trait.PRIDE, 0), 0);
        List<FavorEvent> offering = events(FavorKind.OFFERING, 2, 0);
        assertTrue(FavorabilityCalculator.score(proud, offering, 0) > FavorabilityCalculator.score(humble, offering, 0));
    }

    @Test void scoreStaysWithinBounds() {
        assertTrue(FavorabilityCalculator.score(neutral, events(FavorKind.PACT_BROKEN, 500, 0), 0) >= -100);
        assertTrue(FavorabilityCalculator.score(neutral, events(FavorKind.PACT_KEPT, 500, 0), 0) <= 100);
        assertEquals(0, FavorabilityCalculator.score(neutral, List.of(), 0));
    }
}
