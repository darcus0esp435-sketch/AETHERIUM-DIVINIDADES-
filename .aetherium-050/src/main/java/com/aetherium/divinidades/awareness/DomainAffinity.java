package com.aetherium.divinidades.awareness;

import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** Cuánto le importa a cada divinidad cada tipo de acontecimiento, según su dominio, intereses y rasgos. */
public final class DomainAffinity {
    private DomainAffinity() {}

    private static final Map<ObservationType, String[]> KEYWORDS = new EnumMap<>(ObservationType.class);
    static {
        KEYWORDS.put(ObservationType.BOSS_DEFEATED, new String[]{"guerra", "combate", "batalla", "valor", "fuerza", "forja"});
        KEYWORDS.put(ObservationType.REPEATED_DEFEAT, new String[]{"burla", "humor", "caos", "travesura", "diversi"});
        KEYWORDS.put(ObservationType.SURVIVED_DANGER, new String[]{"protecci", "supervivencia", "guardi"});
        KEYWORDS.put(ObservationType.DISCOVERED_PLACE, new String[]{"explor", "aventura", "mundo", "descubr"});
        KEYWORDS.put(ObservationType.EXTRAORDINARY_ITEM, new String[]{"tesoro", "riqueza", "reliquia", "forja", "artefact"});
        KEYWORDS.put(ObservationType.FEAT, new String[]{"gloria", "hazaña", "honor", "valor", "guerra"});
        KEYWORDS.put(ObservationType.HELPED_OTHERS, new String[]{"protecci", "compasi", "bondad", "cura", "amistad"});
        KEYWORDS.put(ObservationType.PACT_BETRAYED, new String[]{"pacto", "justicia", "juramento", "honor"});
        KEYWORDS.put(ObservationType.OFFERING_MADE, new String[]{"devoci", "ofrenda", "culto", "fe"});
        KEYWORDS.put(ObservationType.FACED_SUPERIOR, new String[]{"valor", "guerra", "desaf"});
        KEYWORDS.put(ObservationType.EXPLORED_WORLD, new String[]{"explor", "viaje", "mundo"});
        KEYWORDS.put(ObservationType.RIFT_PARTICIPATION, new String[]{"grieta", "explor", "aventura", "caos"});
        KEYWORDS.put(ObservationType.FUNNY_EVENT, new String[]{"humor", "juego", "burla", "diversi", "travesura"});
    }

    public static int affinity(DivineProfile p, ObservationType type) {
        int base = switch (type) {
            case BOSS_DEFEATED, FACED_SUPERIOR, FEAT -> 20 + p.trait(Trait.CONFIDENCE) / 5;
            case REPEATED_DEFEAT -> 10 + p.trait(Trait.HUMOR) / 4 + (100 - p.trait(Trait.EMPATHY)) / 5;
            case SURVIVED_DANGER, HELPED_OTHERS -> 15 + p.trait(Trait.EMPATHY) / 4;
            case DISCOVERED_PLACE, EXPLORED_WORLD, EXTRAORDINARY_ITEM, RIFT_PARTICIPATION -> 15 + p.trait(Trait.CURIOSITY) / 3;
            case PACT_BETRAYED -> 15 + p.trait(Trait.PRIDE) / 4;
            case OFFERING_MADE -> 15 + p.trait(Trait.PRIDE) / 5 + p.trait(Trait.GENEROSITY) / 10;
            case FUNNY_EVENT -> 15 + p.trait(Trait.HUMOR) / 3;
        };
        String text = (p.domain() + " " + String.join(" ", p.interests())).toLowerCase(Locale.ROOT);
        for (String kw : KEYWORDS.get(type)) {
            if (text.contains(kw)) { base += 40; break; }
        }
        boolean demonic = p.category() == DivineCategory.DEMON_GOD || p.category() == DivineCategory.DEMON_GODDESS;
        if (demonic && (type == ObservationType.REPEATED_DEFEAT || type == ObservationType.FUNNY_EVENT)) base += 25;
        return Math.max(0, Math.min(100, base));
    }
}
