package com.aetherium.divinidades.ai;

import com.aetherium.divinidades.emotions.Mood;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.util.Random;

/**
 * Alternativa local cuando el motor de IA no está disponible: compone una frase con el estilo de la divinidad
 * y el tema real de la conversación. Es deliberadamente sencilla; la IA aporta variedad cuando está disponible.
 */
public final class LocalLineGenerator {
    public enum Style { PROUD, CURIOUS, GENTLE, MOCKING, NOSTALGIC, WISE, PLAIN }

    private LocalLineGenerator() {}

    public static Style styleOf(DivineProfile p) {
        if (p.category() == DivineCategory.FORGOTTEN_GOD) return Style.NOSTALGIC;
        if (p.trait(Trait.HUMOR) >= 60 && p.trait(Trait.EMPATHY) < 40) return Style.MOCKING;
        if (p.trait(Trait.PRIDE) >= 70) return Style.PROUD;
        if (p.trait(Trait.CURIOSITY) >= 70) return Style.CURIOUS;
        if (p.trait(Trait.INTELLIGENCE) >= 75 && p.trait(Trait.PATIENCE) >= 65) return Style.WISE;
        if (p.trait(Trait.EMPATHY) >= 70) return Style.GENTLE;
        return Style.PLAIN;
    }

    public static String line(DivineProfile p, Mood mood, String topic, Random random) {
        String[] pool = switch (styleOf(p)) {
            case PROUD -> new String[]{"Hablemos de %s. Dudo que alguien más lo comprenda como yo.",
                    "%s... tengo una opinión firme al respecto, y será la que prevalezca.",
                    "No me sorprende lo de %s; ya lo había previsto."};
            case CURIOUS -> new String[]{"¿Qué piensas de %s? Quiero saber más.",
                    "%s me intriga muchísimo. ¿Tú qué has visto?",
                    "Hay algo en %s que no logro explicarme todavía. ¿Me ayudas?"};
            case GENTLE -> new String[]{"Pienso con cariño en %s. Espero que todo salga bien.",
                    "Sobre %s... creo que merece que lo tratemos con cuidado.",
                    "%s me ha dado mucho en qué pensar, amiga mía."};
            case MOCKING -> new String[]{"¿%s? Qué entretenido. Casi me da pena reírme.",
                    "Ah, %s. Si esto es lo más interesante que ocurre, el universo anda escaso de espectáculo.",
                    "%s... no me hagas reír tanto, que se me cae la corona."};
            case NOSTALGIC -> new String[]{"%s me recuerda a otros tiempos, cuando aún se pronunciaba mi nombre.",
                    "Hablar de %s me trae viejos ecos. Antes todo era distinto.",
                    "%s... hace mucho que no pensaba en eso."};
            case WISE -> new String[]{"Sobre %s conviene mirar con calma antes de opinar.",
                    "%s tiene más capas de las que parece. Observemos un poco más.",
                    "Todo lo de %s tendrá su sentido con el tiempo."};
            default -> new String[]{"Sobre %s, tengo mi opinión, aunque prefiero escuchar la tuya.",
                    "%s es un asunto que merece atención.",
                    "Me han llegado noticias de %s."};
        };
        String base = String.format(pool[random.nextInt(pool.length)], topic);
        if (mood == Mood.ANGRY) return base + " Y no estoy de humor para rodeos.";
        if (mood == Mood.JOY) return base + " Hoy me siento de buen ánimo.";
        return base;
    }
}
