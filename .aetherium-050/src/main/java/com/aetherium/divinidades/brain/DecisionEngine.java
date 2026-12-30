package com.aetherium.divinidades.brain;

import com.aetherium.divinidades.emotions.EmotionalState;
import com.aetherium.divinidades.emotions.Mood;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

/**
 * Decisión autónoma por utilidad: cada intención recibe una puntuación según personalidad, emoción y contexto,
 * y se elige la mejor con algo de variación. No usa IA ni se ejecuta por tick: se consulta por eventos y por intervalos.
 */
public final class DecisionEngine {
    public record Context(DivineProfile profile, EmotionalState mood, boolean playersOnline, boolean hasPeers,
                          boolean hasInterestingPlayer, boolean hasPendingFacts, boolean hasPast) {}
    public record Decision(DivineIntent intent, double utility) {}

    public Map<DivineIntent, Double> utilities(Context c) {
        DivineProfile p = c.profile();
        EmotionalState m = c.mood();
        int curiosity = p.trait(Trait.CURIOSITY), empathy = p.trait(Trait.EMPATHY), humor = p.trait(Trait.HUMOR);
        int pride = p.trait(Trait.PRIDE), generosity = p.trait(Trait.GENEROSITY), patience = p.trait(Trait.PATIENCE);
        int confidence = p.trait(Trait.CONFIDENCE);
        EnumMap<DivineIntent, Double> u = new EnumMap<>(DivineIntent.class);
        // El silencio es un comportamiento válido: gana si la divinidad es paciente, orgullosa o está tranquila.
        u.put(DivineIntent.STAY_SILENT, 30.0 + patience * 0.25 + pride * 0.1 + m.level(Mood.CALM) * 0.1);
        u.put(DivineIntent.CHAT_WITH_DIVINITY, c.hasPeers()
                ? 10.0 + curiosity * 0.25 + humor * 0.15 + (c.hasPendingFacts() ? 25 : 0) + m.level(Mood.AMUSED) * 0.3 + m.level(Mood.CURIOUS) * 0.3
                : 0.0);
        u.put(DivineIntent.OBSERVE_PLAYER, c.hasInterestingPlayer() ? 15.0 + curiosity * 0.3 + m.level(Mood.CURIOUS) * 0.3 : 0.0);
        u.put(DivineIntent.SPONSOR_PLAYER, c.hasInterestingPlayer() && c.playersOnline()
                ? 5.0 + generosity * 0.35 + m.level(Mood.JOY) * 0.3 + m.level(Mood.PROUD) * 0.1 - pride * 0.1 : 0.0);
        u.put(DivineIntent.PROPOSE_PACT, c.hasInterestingPlayer() && c.playersOnline()
                ? 2.0 + confidence * 0.2 + curiosity * 0.15 + generosity * 0.1 : 0.0);
        u.put(DivineIntent.VISIT_WORLD, 5.0 + curiosity * 0.3 + (p.category() == DivineCategory.CONSTELLATION ? 10 : 0));
        u.put(DivineIntent.REMINISCE, c.hasPast()
                ? 5.0 + m.level(Mood.NOSTALGIC) * 0.5 + (p.category() == DivineCategory.FORGOTTEN_GOD ? 25 : 0) + m.level(Mood.SAD) * 0.2
                : 0.0);
        u.put(DivineIntent.HOST_MEETING, c.hasPeers() ? 3.0 + empathy * 0.1 + confidence * 0.15 + generosity * 0.1 : 0.0);
        u.put(DivineIntent.SHARE_DISCOVERY, c.hasPeers() ? 5.0 + curiosity * 0.25 + m.level(Mood.JOY) * 0.2 : 0.0);
        return u;
    }

    public Decision decide(Context c, Random random) {
        Map<DivineIntent, Double> u = utilities(c);
        DivineIntent best = DivineIntent.STAY_SILENT;
        double bestScore = -1;
        for (Map.Entry<DivineIntent, Double> e : u.entrySet()) {
            double noisy = e.getValue() * (0.9 + random.nextDouble() * 0.2);
            if (noisy > bestScore) { best = e.getKey(); bestScore = noisy; }
        }
        return new Decision(best, bestScore);
    }
}
