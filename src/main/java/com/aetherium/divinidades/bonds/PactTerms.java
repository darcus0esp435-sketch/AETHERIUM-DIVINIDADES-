package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.util.Locale;
import java.util.Random;

/** Condiciones que una divinidad ofrece según su personalidad y dominio. Los pactos son compromisos, no bonificaciones. */
public record PactTerms(String conditions, String benefits, String obligations, String breach, long durationMillis) {
    private static final long DAY = 86_400_000L;

    public static PactTerms forProfile(DivineProfile p, InterestLevel level) {
        String domain = p.domain().isBlank() ? "mi dominio" : p.domain();
        String text = (p.domain() + " " + String.join(" ", p.interests())).toLowerCase(Locale.ROOT);
        String blessing = text.contains("protecci") ? "mi bendición de protección"
                : (text.contains("guerra") || text.contains("combate") || text.contains("forja")) ? "mi bendición de fuerza"
                : (text.contains("riqueza") || text.contains("tesoro")) ? "mi bendición de fortuna"
                : (text.contains("explor") || text.contains("aventura")) ? "mi bendición de ligereza"
                : "mi favor";
        String obligations;
        if (p.trait(Trait.PRIDE) >= 70) obligations = "Demostrar tu valor completando una hazaña digna de mi nombre";
        else if (p.trait(Trait.CURIOSITY) >= 70) obligations = "Mostrarme un lugar o un mundo que yo no conozca";
        else if (p.trait(Trait.EMPATHY) >= 70) obligations = "Ayudar a otros viajeros que estén en peligro";
        else obligations = "Mantener tu palabra y honrar este pacto";
        boolean permanent = level.atLeast(InterestLevel.FASCINATION) && p.trait(Trait.CONFIDENCE) >= 70;
        return new PactTerms("Un pacto de " + domain + " con " + p.displayName(),
                "Contarás con " + blessing + " y mi atención cuando la necesites", obligations,
                "Retiraré mi favor y dejaré de patrocinarte", permanent ? 0 : 14 * DAY);
    }

    /** ¿Acepta la divinidad la contraoferta? Las generosas y empáticas ceden más; las orgullosas, menos. */
    public static boolean acceptsCounter(DivineProfile p, Random random) {
        double chance = p.trait(Trait.GENEROSITY) * 0.5 + p.trait(Trait.EMPATHY) * 0.3 + (100 - p.trait(Trait.PRIDE)) * 0.2;
        return random.nextInt(100) < chance;
    }
}
