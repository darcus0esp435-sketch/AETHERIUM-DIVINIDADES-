package com.aetherium.divinidades.relationships;

import com.aetherium.divinidades.state.DivineStateStore;

import java.sql.SQLException;
import java.util.EnumMap;
import java.util.Map;

/** Relaciones dirigidas entre divinidades (lo que A siente por B), de -100 a 100, persistentes. */
public final class SocialGraph {
    private final DivineStateStore state;

    public SocialGraph(DivineStateStore state) { this.state = state; }

    private static String key(String other, SocialFeeling f) { return "rel." + other + "." + f.name(); }

    public int get(String from, String to, SocialFeeling feeling) throws SQLException {
        return (int) state.getLong(from, key(to, feeling), 0);
    }

    public int adjust(String from, String to, SocialFeeling feeling, int delta, long now) throws SQLException {
        if (from.equals(to)) throw new IllegalArgumentException("Una divinidad no se relaciona consigo misma.");
        return (int) state.adjust(from, key(to, feeling), delta, -100, 100, now);
    }

    public Map<SocialFeeling, Integer> all(String from, String to) throws SQLException {
        EnumMap<SocialFeeling, Integer> out = new EnumMap<>(SocialFeeling.class);
        for (SocialFeeling f : SocialFeeling.values()) out.put(f, get(from, to, f));
        return out;
    }

    /** Afinidad global de -100 a 100: lo que atrae suma, lo que aleja resta. */
    public int affinity(String from, String to) throws SQLException {
        return affinityOf(all(from, to));
    }

    public static int affinityOf(Map<SocialFeeling, Integer> v) {
        int positive = v.getOrDefault(SocialFeeling.FRIENDSHIP, 0) + v.getOrDefault(SocialFeeling.TRUST, 0)
                + v.getOrDefault(SocialFeeling.RESPECT, 0) + v.getOrDefault(SocialFeeling.ADMIRATION, 0)
                + v.getOrDefault(SocialFeeling.ALLIANCE, 0) + v.getOrDefault(SocialFeeling.CURIOSITY, 0) / 2;
        int negative = v.getOrDefault(SocialFeeling.RIVALRY, 0) + v.getOrDefault(SocialFeeling.JEALOUSY, 0)
                + v.getOrDefault(SocialFeeling.ANTIPATHY, 0);
        return Math.max(-100, Math.min(100, (positive - negative) / 3));
    }

    /** Se conocen si hay alguna relación registrada en cualquiera de los dos sentidos. */
    public boolean know(String a, String b) throws SQLException {
        return !state.withPrefix(a, "rel." + b + ".").isEmpty() || !state.withPrefix(b, "rel." + a + ".").isEmpty();
    }
}
