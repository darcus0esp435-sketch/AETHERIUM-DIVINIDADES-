package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;

/**
 * Juzga una ofrenda según los gustos de la divinidad. Una ofrenda mejora la relación, pero nunca garantiza
 * por sí sola un pacto ni una recompensa.
 */
public final class OfferingEvaluator {
    public enum Reaction { LIKED, NEUTRAL, DISLIKED }
    public record Result(Reaction reaction, double favorWeight, String summary) {}

    private OfferingEvaluator() {}

    private static final Map<String, String> SPANISH = Map.ofEntries(
            Map.entry("diamond", "diamante"), Map.entry("gold", "oro"), Map.entry("iron", "hierro"), Map.entry("emerald", "esmeralda"),
            Map.entry("netherite", "netherita"), Map.entry("copper", "cobre"), Map.entry("coal", "carbon"), Map.entry("redstone", "redstone"),
            Map.entry("lapis", "lapislazuli"), Map.entry("amethyst", "amatista"), Map.entry("sword", "espada"), Map.entry("bow", "arco"),
            Map.entry("book", "libro"), Map.entry("apple", "manzana"), Map.entry("bread", "pan"), Map.entry("flower", "flor"),
            Map.entry("star", "estrella"), Map.entry("pearl", "perla"), Map.entry("totem", "totem"), Map.entry("crystal", "cristal"),
            Map.entry("potion", "pocion"), Map.entry("wheat", "trigo"), Map.entry("fish", "pescado"), Map.entry("bone", "hueso"));

    public static Result evaluate(DivineProfile p, String itemKey, int amount) {
        String tokens = describe(itemKey);
        boolean liked = matches(p.interests(), tokens), disliked = matches(p.dislikes(), tokens);
        int amt = Math.max(1, Math.min(64, amount));
        double scale = 0.6 + Math.min(1.0, Math.log(1 + amt) / 4.0);
        if (disliked) return new Result(Reaction.DISLIKED, 0.4, "no le agrada esta ofrenda");
        if (liked) return new Result(Reaction.LIKED, 1.0 + scale + p.trait(Trait.PRIDE) / 100.0, "aprecia esta ofrenda");
        return new Result(Reaction.NEUTRAL, 0.5 * scale, "recibe la ofrenda sin demasiado interés");
    }

    /** Texto comparable del objeto: nombre en inglés y su equivalente en español, sin tildes. */
    static String describe(String itemKey) {
        StringBuilder sb = new StringBuilder();
        for (String part : itemKey.toLowerCase(Locale.ROOT).split("[_\\s:.-]+")) {
            sb.append(part).append(' ');
            String es = SPANISH.get(part);
            if (es != null) sb.append(es).append(' ');
        }
        return normalize(sb.toString());
    }

    private static boolean matches(java.util.List<String> preferences, String itemTokens) {
        for (String pref : preferences) {
            for (String word : normalize(pref).split("\\s+")) {
                if (word.length() < 4) continue;
                String stem = word.substring(0, Math.min(word.length(), 5));
                if (itemTokens.contains(stem)) return true;
            }
        }
        return false;
    }

    private static String normalize(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }
}
