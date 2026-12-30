package com.aetherium.divinidades.emotions;

import java.util.EnumMap;
import java.util.Map;

/** Estado emocional inmutable: intensidad de 0 a 100 por emoción, con decaimiento temporal hacia la calma. */
public record EmotionalState(Map<Mood, Integer> levels, long updatedAt) {
    public EmotionalState {
        EnumMap<Mood, Integer> copy = new EnumMap<>(Mood.class);
        for (Mood m : Mood.values()) copy.put(m, 0);
        if (levels != null) for (Map.Entry<Mood, Integer> e : levels.entrySet())
            copy.put(e.getKey(), Math.max(0, Math.min(100, e.getValue())));
        levels = Map.copyOf(copy);
    }

    public static EmotionalState calm(long now) { return new EmotionalState(Map.of(), now); }

    public int level(Mood mood) { return levels.get(mood); }

    public EmotionalState adjust(Map<Mood, Integer> deltas, long now) {
        EnumMap<Mood, Integer> next = new EnumMap<>(Mood.class);
        next.putAll(levels);
        for (Map.Entry<Mood, Integer> d : deltas.entrySet()) next.put(d.getKey(), level(d.getKey()) + d.getValue());
        return new EmotionalState(next, now);
    }

    /** Cada emoción pierde intensidad con una vida media; el paso del tiempo devuelve la calma. */
    public EmotionalState decayedTo(long now, long halfLifeMillis) {
        long elapsed = Math.max(0, now - updatedAt);
        if (elapsed == 0 || halfLifeMillis <= 0) return new EmotionalState(levels, now);
        double factor = Math.pow(0.5, (double) elapsed / halfLifeMillis);
        EnumMap<Mood, Integer> next = new EnumMap<>(Mood.class);
        for (Mood m : Mood.values()) next.put(m, (int) Math.round(level(m) * factor));
        return new EmotionalState(next, now);
    }

    /** Emoción más intensa; CALM si todas están por debajo de 10. */
    public Mood dominant() {
        Mood best = Mood.CALM;
        int bestLevel = 9;
        for (Mood m : Mood.values()) {
            if (m == Mood.CALM) continue;
            if (level(m) > bestLevel) { best = m; bestLevel = level(m); }
        }
        return best;
    }
}
