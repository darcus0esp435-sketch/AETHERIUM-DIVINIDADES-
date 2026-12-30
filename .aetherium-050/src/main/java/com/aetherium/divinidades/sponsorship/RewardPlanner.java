package com.aetherium.divinidades.sponsorship;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.manifest.Icon;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;

/**
 * Elige qué enviaría una divinidad según su personalidad, dominio, generosidad, interés, la importancia del
 * acontecimiento y su presupuesto. La IA puede proponer; este planificador solo produce propuestas del catálogo cerrado.
 */
public final class RewardPlanner {
    public enum BlessingKind { PROTECTION, FORTUNE, STRENGTH, SWIFTNESS, REGENERATION }

    private RewardPlanner() {}

    public static Optional<Reward> plan(DivineProfile p, InterestLevel level, int significance, long availableBudget,
                                        long maxPerReward, Random random) {
        long cap = Math.min(maxPerReward, availableBudget / 2);
        if (cap < 10) return Optional.empty();
        double levelMult = switch (level) {
            case INTEREST -> 1.0;
            case HIGH_INTEREST -> 1.5;
            case FASCINATION -> 2.0;
            case SPECIAL_BOND -> 3.0;
            default -> 0.6;
        };
        double base = significance * 20 * (0.5 + p.trait(Trait.GENEROSITY) / 100.0) * levelMult;
        if (significance >= 9) base *= 2; // hazañas extraordinarias: recompensa excepcional
        long value = Math.min(cap, niceRound(Math.round(base)));
        String domain = (p.domain() + " " + String.join(" ", p.interests())).toLowerCase(Locale.ROOT);
        boolean wealthy = has(domain, "riqueza", "tesoro", "mercad", "comercio");
        boolean protective = has(domain, "protecci", "cura", "compasi", "bondad", "supervivencia");
        boolean martial = has(domain, "guerra", "combate", "batalla", "forja", "valor");
        boolean explorer = has(domain, "explor", "aventura", "viaje", "mundo");

        int acWeight = wealthy ? 60 : 25;
        if (p.category() == DivineCategory.DEMON_GOD || p.category() == DivineCategory.DEMON_GODDESS) acWeight += 20;
        int blessingWeight = (protective || martial || wealthy || explorer) ? 20 : 5;
        int itemWeight = 100 - acWeight - blessingWeight;
        int roll = random.nextInt(100);

        if (roll < acWeight) return Optional.of(ac(value));
        if (roll < acWeight + blessingWeight) {
            long cost = Math.max(10, value / 2);
            if (cost <= cap) return Optional.of(blessing(blessingFor(protective, martial, wealthy, explorer), cost, value));
        }
        Optional<ItemCatalog.Entry> entry = pickItem(poolFor(protective, martial, wealthy, explorer), value, cap, random);
        return Optional.of(entry.map(e -> new Reward(Reward.Kind.ITEM, e.valueAc(), e.key(), e.amount(), e.displayName(), e.icon()))
                .orElseGet(() -> ac(value)));
    }

    private static Reward ac(long value) { return new Reward(Reward.Kind.AC, value, null, 0, value + " AC", Icon.AC_COINS); }

    private static Reward blessing(BlessingKind kind, long cost, long value) {
        int seconds = (int) Math.max(60, Math.min(600, value * 2));
        String name = switch (kind) {
            case PROTECTION -> "Bendición de protección";
            case FORTUNE -> "Bendición de fortuna";
            case STRENGTH -> "Bendición de fuerza";
            case SWIFTNESS -> "Bendición de ligereza";
            case REGENERATION -> "Bendición de vitalidad";
        };
        return new Reward(Reward.Kind.BLESSING, cost, kind.name(), seconds, name, Icon.BLESSING);
    }

    /** Bendición propia de una divinidad según su dominio e intereses. */
    public static BlessingKind blessingOf(DivineProfile p) {
        String d = (p.domain() + " " + String.join(" ", p.interests())).toLowerCase(Locale.ROOT);
        return blessingFor(has(d, "protecci", "cura", "compasi", "bondad", "supervivencia", "vida"), has(d, "guerra", "combate", "batalla", "forja", "valor"),
                has(d, "riqueza", "tesoro", "mercad", "comercio"), has(d, "explor", "aventura", "viaje", "mundo"));
    }

    private static BlessingKind blessingFor(boolean protective, boolean martial, boolean wealthy, boolean explorer) {
        if (protective) return BlessingKind.PROTECTION;
        if (martial) return BlessingKind.STRENGTH;
        if (wealthy) return BlessingKind.FORTUNE;
        if (explorer) return BlessingKind.SWIFTNESS;
        return BlessingKind.REGENERATION;
    }

    private static List<String> poolFor(boolean protective, boolean martial, boolean wealthy, boolean explorer) {
        if (protective) return List.of("GOLDEN_APPLE", "POTION_HEALING", "COOKED_BEEF", "BREAD", "GOLDEN_CARROT");
        if (martial) return List.of("IRON_CHESTPLATE", "IRON_SWORD", "BOW", "ARROW", "IRON_INGOT");
        if (wealthy) return List.of("DIAMOND", "EMERALD", "GOLD_INGOT", "IRON_INGOT");
        if (explorer) return List.of("ENDER_PEARL", "EXPERIENCE_BOTTLE", "GOLDEN_CARROT", "COOKED_BEEF");
        return List.of("GOLDEN_APPLE", "EXPERIENCE_BOTTLE", "EMERALD", "COOKED_BEEF", "BREAD");
    }

    /** Entre los objetos del grupo que caben en el presupuesto, el más valioso sin superar el valor deseado (con variedad). */
    static Optional<ItemCatalog.Entry> pickItem(List<String> pool, long desired, long cap, Random random) {
        List<ItemCatalog.Entry> fits = new ArrayList<>();
        for (String key : pool) {
            Optional<ItemCatalog.Entry> e = ItemCatalog.find(key);
            if (e.isPresent() && e.get().valueAc() <= cap && e.get().valueAc() <= Math.max(desired * 13 / 10, 10)) fits.add(e.get());
        }
        if (fits.isEmpty()) return Optional.empty();
        fits.sort((a, b) -> Integer.compare(b.valueAc(), a.valueAc()));
        int top = Math.min(2, fits.size());
        return Optional.of(fits.get(random.nextInt(top)));
    }

    static long niceRound(long v) {
        if (v < 10) return 10;
        if (v < 200) return Math.round(v / 10.0) * 10;
        if (v < 1000) return Math.round(v / 50.0) * 50;
        return Math.round(v / 100.0) * 100;
    }

    private static boolean has(String text, String... keys) {
        for (String k : keys) if (text.contains(k)) return true;
        return false;
    }
}
