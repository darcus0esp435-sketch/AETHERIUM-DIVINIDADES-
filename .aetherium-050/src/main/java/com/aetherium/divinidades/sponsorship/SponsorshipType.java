package com.aetherium.divinidades.sponsorship;

import com.aetherium.divinidades.awareness.ObservationType;

public enum SponsorshipType {
    SPONTANEOUS, COMBAT, EXPLORATION, SURVIVAL, FEAT, RECURRING, SPECIAL;

    public static SponsorshipType of(ObservationType type, int significance) {
        if (significance >= 9) return SPECIAL;
        return switch (type) {
            case BOSS_DEFEATED, FACED_SUPERIOR -> COMBAT;
            case DISCOVERED_PLACE, EXPLORED_WORLD, RIFT_PARTICIPATION -> EXPLORATION;
            case SURVIVED_DANGER, REPEATED_DEFEAT -> SURVIVAL;
            case FEAT -> FEAT;
            default -> SPONTANEOUS;
        };
    }
}
