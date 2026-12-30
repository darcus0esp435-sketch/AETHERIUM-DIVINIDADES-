package com.aetherium.divinidades.emotions;

import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.util.EnumMap;
import java.util.Map;

/** Cómo reacciona emocionalmente una divinidad según su personalidad. La misma escena afecta distinto a cada entidad. */
public final class EmotionRules {
    private EmotionRules() {}

    public static Map<Mood, Integer> reactionTo(DivineProfile p, ObservationType type, int significance) {
        int scale = Math.max(1, Math.min(10, significance));
        EnumMap<Mood, Integer> out = new EnumMap<>(Mood.class);
        int empathy = p.trait(Trait.EMPATHY), humor = p.trait(Trait.HUMOR), pride = p.trait(Trait.PRIDE);
        int curiosity = p.trait(Trait.CURIOSITY), temper = p.trait(Trait.TEMPER);
        int cruelty = Math.max(0, 100 - empathy);
        switch (type) {
            case BOSS_DEFEATED, FEAT, FACED_SUPERIOR -> {
                add(out, Mood.PROUD, pride * scale / 25);
                add(out, Mood.JOY, (100 - temper) * scale / 40);
                add(out, Mood.CURIOUS, curiosity * scale / 30);
            }
            case REPEATED_DEFEAT -> {
                add(out, Mood.AMUSED, humor * cruelty * scale / 8000);
                add(out, Mood.SAD, empathy * scale / 25);
            }
            case SURVIVED_DANGER -> {
                add(out, Mood.JOY, empathy * scale / 30);
                add(out, Mood.CURIOUS, curiosity * scale / 35);
            }
            case DISCOVERED_PLACE, EXPLORED_WORLD, EXTRAORDINARY_ITEM -> add(out, Mood.CURIOUS, curiosity * scale / 15);
            case HELPED_OTHERS, OFFERING_MADE -> {
                add(out, Mood.JOY, empathy * scale / 20);
                add(out, Mood.PROUD, pride * scale / 40);
            }
            case PACT_BETRAYED -> {
                add(out, Mood.ANGRY, (temper + pride) * scale / 20);
                add(out, Mood.SAD, empathy * scale / 30);
            }
            case RIFT_PARTICIPATION -> add(out, Mood.CURIOUS, curiosity * scale / 25);
            case FUNNY_EVENT -> add(out, Mood.AMUSED, (humor + 20) * scale / 12);
        }
        return out;
    }

    private static void add(Map<Mood, Integer> out, Mood mood, int value) {
        if (value > 0) out.merge(mood, Math.min(60, value), Integer::sum);
    }
}
