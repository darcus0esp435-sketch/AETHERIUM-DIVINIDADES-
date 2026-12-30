package com.aetherium.divinidades.emotions;

import com.aetherium.divinidades.state.DivineStateStore;

import java.sql.SQLException;
import java.util.EnumMap;
import java.util.Map;

/** Estado emocional persistente de cada divinidad. */
public final class EmotionService {
    private final DivineStateStore state;
    private final long halfLifeMillis;

    public EmotionService(DivineStateStore state, long halfLifeMillis) {
        this.state = state;
        this.halfLifeMillis = halfLifeMillis;
    }

    public EmotionalState get(String entityId, long now) throws SQLException {
        EnumMap<Mood, Integer> levels = new EnumMap<>(Mood.class);
        for (Mood m : Mood.values()) levels.put(m, (int) state.getLong(entityId, "emotion." + m.name(), 0));
        long updated = state.getLong(entityId, "emotion.updated", now);
        return new EmotionalState(levels, updated).decayedTo(now, halfLifeMillis);
    }

    public EmotionalState apply(String entityId, Map<Mood, Integer> deltas, long now) throws SQLException {
        EmotionalState next = get(entityId, now).adjust(deltas, now);
        for (Mood m : Mood.values()) state.putLong(entityId, "emotion." + m.name(), next.level(m), now);
        state.putLong(entityId, "emotion.updated", now, now);
        return next;
    }
}
