package com.aetherium.divinidades.brain;

import com.aetherium.divinidades.emotions.EmotionalState;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class DecisionEngineTest {
    private final DecisionEngine engine = new DecisionEngine();

    @Test void patientAndProudDivinityPrefersSilenceWhenNothingHappens() {
        var p = Profiles.make("orgullosa", DivineCategory.GOD, "", List.of(), Profiles.traits(Trait.PATIENCE, 80, Trait.PRIDE, 80, Trait.CURIOSITY, 20), 0);
        var ctx = new DecisionEngine.Context(p, EmotionalState.calm(0), false, false, false, false, false);
        for (long seed = 0; seed < 20; seed++)
            assertEquals(DivineIntent.STAY_SILENT, engine.decide(ctx, new Random(seed)).intent());
    }

    @Test void curiousDivinityWithNewsWantsToTalk() {
        var p = Profiles.make("curiosa", DivineCategory.CONSTELLATION, "", List.of(),
                Profiles.traits(Trait.CURIOSITY, 95, Trait.PATIENCE, 10, Trait.PRIDE, 10, Trait.HUMOR, 50), 0);
        var ctx = new DecisionEngine.Context(p, EmotionalState.calm(0), false, true, false, true, false);
        for (long seed = 0; seed < 20; seed++)
            assertEquals(DivineIntent.CHAT_WITH_DIVINITY, engine.decide(ctx, new Random(seed)).intent());
    }

    @Test void unavailableOptionsHaveNoUtility() {
        var ctx = new DecisionEngine.Context(Profiles.plain("x1"), EmotionalState.calm(0), false, false, false, false, false);
        var u = engine.utilities(ctx);
        assertEquals(0.0, u.get(DivineIntent.CHAT_WITH_DIVINITY));
        assertEquals(0.0, u.get(DivineIntent.SPONSOR_PLAYER));
        assertEquals(0.0, u.get(DivineIntent.REMINISCE));
    }
}
