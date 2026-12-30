package com.aetherium.divinidades.manifest;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.util.Random;

/** Cada divinidad decide cuánto revelar según su interés y su carácter. */
public final class RevelationPolicy {
    private RevelationPolicy() {}

    public static Revelation choose(DivineProfile p, InterestLevel level, Random random) {
        int pride = p.trait(Trait.PRIDE), confidence = p.trait(Trait.CONFIDENCE);
        if (level.ordinal() <= InterestLevel.OCCASIONAL_OBSERVATION.ordinal()) return Revelation.ANONYMOUS;
        if (level == InterestLevel.INTEREST) return Revelation.PARTIAL;
        if (level == InterestLevel.HIGH_INTEREST) {
            // Las entidades confiadas se muestran antes; las reservadas siguen siendo una categoría sin nombre.
            return random.nextInt(100) < confidence ? Revelation.IDENTIFIED : Revelation.PARTIAL;
        }
        if (confidence >= 60 && random.nextInt(100) < 20 + pride / 5) return Revelation.DIRECT;
        return Revelation.IDENTIFIED;
    }
}
