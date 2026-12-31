package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.util.Locale;

/** Define el favor que encaja con el dominio y el carácter de una divinidad. */
public record FavorPlan(FavorService.Kind kind, String description) {
    public static FavorPlan forProfile(DivineProfile p) {
        String text = (p.domain() + " " + String.join(" ", p.interests())).toLowerCase(Locale.ROOT);
        if (has(text, "guerra", "combate", "batalla", "valor", "forja") || p.trait(Trait.PRIDE) >= 75)
            return new FavorPlan(FavorService.Kind.JOIN_EXPEDITION, "Demuestra tu valor derrotando a una criatura poderosa.");
        if (has(text, "protecci", "cura", "compasi", "bondad", "vida") || p.trait(Trait.EMPATHY) >= 75)
            return new FavorPlan(FavorService.Kind.HELP_ENTITY, "Ayuda a otros viajeros que estén en peligro.");
        if (has(text, "explor", "aventura", "viaje", "mundo", "descubr") || p.trait(Trait.CURIOSITY) >= 70)
            return new FavorPlan(FavorService.Kind.INVESTIGATE, "Explora un lugar que aún no conozcas y cuéntame qué encuentras.");
        return new FavorPlan(FavorService.Kind.INVESTIGATE, "Participa en una Grieta y vuelve con lo que hayas visto.");
    }

    private static boolean has(String text, String... keys) {
        for (String key : keys) if (text.contains(key)) return true;
        return false;
    }
}
