package com.aetherium.divinidades.awareness;

import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.state.DivineStateStore;

import java.sql.SQLException;
import java.util.UUID;

/**
 * Interés individual de cada divinidad por cada jugador (0 a 100). Se erosiona con el tiempo, pero nunca del todo,
 * y los umbrales dependen de la personalidad: una entidad orgullosa tarda más en fascinarse que una curiosa.
 */
public final class InterestTracker {
    private static final long DAY_MS = 86_400_000L;
    private final DivineStateStore state;
    private final double decayPerDay;

    public InterestTracker(DivineStateStore state, double decayPerDay) {
        this.state = state;
        this.decayPerDay = decayPerDay;
    }

    private static String scoreKey(UUID p) { return "interest." + p; }
    private static String timeKey(UUID p) { return "interest-at." + p; }
    private static String bondKey(UUID p) { return "bond." + p; }

    public int score(String entityId, UUID player, long now) throws SQLException {
        long stored = state.getLong(entityId, scoreKey(player), 0);
        long at = state.getLong(entityId, timeKey(player), now);
        double days = Math.max(0, now - at) / (double) DAY_MS;
        return (int) Math.max(0, Math.round(stored - days * decayPerDay));
    }

    public int add(String entityId, UUID player, int delta, long now) throws SQLException {
        int next = Math.max(0, Math.min(100, score(entityId, player, now) + delta));
        state.putLong(entityId, scoreKey(player), next, now);
        state.putLong(entityId, timeKey(player), now, now);
        return next;
    }

    public void markSpecialBond(String entityId, UUID player, long now) throws SQLException {
        state.putBoolean(entityId, bondKey(player), true, now);
    }

    public boolean hasSpecialBond(String entityId, UUID player) throws SQLException {
        return state.getBoolean(entityId, bondKey(player), false);
    }

    public InterestLevel level(DivineProfile profile, String entityId, UUID player, long now) throws SQLException {
        return levelFor(profile, score(entityId, player, now), hasSpecialBond(entityId, player));
    }

    /** Umbrales para curiosidad, observación ocasional, interés, interés elevado y fascinación, ajustados por personalidad. */
    public static InterestLevel levelFor(DivineProfile p, int score, boolean specialBond) {
        int shift = (p.trait(Trait.PRIDE) - p.trait(Trait.CURIOSITY)) / 10;
        int[] thresholds = {1, 10 + shift, 25 + shift, 45 + shift, 65 + shift, 85 + shift};
        InterestLevel[] levels = {InterestLevel.CURIOSITY, InterestLevel.OCCASIONAL_OBSERVATION, InterestLevel.INTEREST,
                InterestLevel.HIGH_INTEREST, InterestLevel.FASCINATION, InterestLevel.SPECIAL_BOND};
        InterestLevel result = InterestLevel.UNAWARE;
        for (int i = 0; i < thresholds.length; i++) {
            if (score >= Math.max(1, thresholds[i])) result = levels[i];
        }
        if (result == InterestLevel.SPECIAL_BOND && !specialBond) result = InterestLevel.FASCINATION;
        return result;
    }
}
