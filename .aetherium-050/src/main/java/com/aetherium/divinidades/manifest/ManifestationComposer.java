package com.aetherium.divinidades.manifest;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.emotions.Mood;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

/** Compone el mensaje narrativo a partir de la identidad, el tono, el nivel de revelación y lo que ocurrió. */
public final class ManifestationComposer {
    public record Manifestation(String text, Icon icon, Tone tone) {}

    private ManifestationComposer() {}

    public static Tone toneFor(DivineProfile p, ObservationType type, InterestLevel level, Mood dominant) {
        boolean demonic = isDemonic(p.category());
        switch (type) {
            case PACT_BETRAYED: return Tone.DISPLEASED;
            case FUNNY_EVENT: return Tone.AMUSED;
            case OFFERING_MADE: return Tone.RECOGNIZING;
            case REPEATED_DEFEAT:
                if (demonic || (p.trait(Trait.HUMOR) >= 50 && p.trait(Trait.EMPATHY) < 50)) return Tone.MOCKING;
                return Tone.INTRIGUED;
            case BOSS_DEFEATED:
            case FEAT:
            case FACED_SUPERIOR:
            case SURVIVED_DANGER:
                if (level.atLeast(InterestLevel.FASCINATION)) return Tone.RECOGNIZING;
                return p.trait(Trait.CONFIDENCE) >= 60 || p.trait(Trait.PRIDE) >= 60 ? Tone.ADMIRING : Tone.INTRIGUED;
            default:
                if (dominant == Mood.AMUSED) return Tone.AMUSED;
                if (dominant == Mood.CURIOUS) return Tone.INTRIGUED;
                return Tone.OBSERVING;
        }
    }

    public static Manifestation compose(DivineProfile p, Tone tone, Revelation revelation, ObservationType type) {
        boolean demonic = isDemonic(p.category());
        boolean fem = revelation == Revelation.ANONYMOUS || isFeminine(p.category());
        String ending = fem ? "a" : "o";
        String sentence;
        if (revelation == Revelation.DIRECT) {
            sentence = subject(p, revelation) + " ha decidido presentarse ante ti";
            return new Manifestation("«" + sentence + "».", Icon.INVITATION, tone);
        }
        if (revelation == Revelation.ANONYMOUS && tone == Tone.OBSERVING && !demonic) {
            sentence = "Sientes que alguien observa tus pasos";
        } else {
            String s = subject(p, revelation);
            sentence = switch (tone) {
                case OBSERVING -> s + " te observa con considerable interés";
                case INTRIGUED -> s + " parece intrigad" + ending + " por tus acciones";
                case AMUSED -> s + " parece divertid" + ending + " por tus acciones";
                case MOCKING -> type == ObservationType.REPEATED_DEFEAT
                        ? s + " se ríe de tu desafortunada actuación" : s + " se burla de tus decisiones";
                case ADMIRING -> s + " contempla tu hazaña con admiración";
                case RECOGNIZING -> type == ObservationType.OFFERING_MADE
                        ? s + " ha reparado en tu ofrenda" : s + " ha reconocido tu hazaña";
                case DISPLEASED -> type == ObservationType.PACT_BETRAYED
                        ? s + " no olvida que traicionaste tu pacto" : s + " no oculta su descontento contigo";
            };
        }
        return new Manifestation("«" + sentence + "».", iconFor(tone, type), tone);
    }

    static Icon iconFor(Tone tone, ObservationType type) {
        if (type == ObservationType.PACT_BETRAYED) return Icon.RUPTURE;
        if (type == ObservationType.OFFERING_MADE) return Icon.GIFT;
        return switch (tone) {
            case OBSERVING -> Icon.OBSERVATION;
            case INTRIGUED -> Icon.INTEREST;
            case AMUSED -> Icon.AMUSEMENT;
            case MOCKING -> Icon.MOCKERY;
            case ADMIRING -> Icon.SURPRISE;
            case RECOGNIZING -> Icon.RECOGNITION;
            case DISPLEASED -> Icon.ANGER;
        };
    }

    public static String subject(DivineProfile p, Revelation revelation) {
        DivineCategory c = p.category();
        boolean demonic = isDemonic(c);
        switch (revelation) {
            case ANONYMOUS:
                return demonic ? "Una presencia oscura" : "Una presencia desconocida";
            case PARTIAL:
                return switch (c) {
                    case CONSTELLATION -> "Una constelación";
                    case GODDESS -> "Una diosa";
                    case GOD -> "Un dios";
                    case DEMON_GOD -> "Un dios demonio";
                    case DEMON_GODDESS -> "Una diosa demonio";
                    case FORGOTTEN_GOD -> "Un dios olvidado";
                    case MYTHICAL_ENTITY -> "Una entidad mítica";
                    case DEMIGOD -> "Un semidiós";
                    case GUARDIAN -> "Un guardián";
                    case SPIRIT -> "Un espíritu";
                };
            default:
                return switch (c) {
                    case CONSTELLATION -> "La constelación " + p.displayName();
                    case GODDESS -> "La diosa " + p.displayName();
                    case GOD -> "El dios " + p.displayName();
                    default -> p.displayName();
                };
        }
    }

    static boolean isDemonic(DivineCategory c) { return c == DivineCategory.DEMON_GOD || c == DivineCategory.DEMON_GODDESS; }

    static boolean isFeminine(DivineCategory c) {
        return c == DivineCategory.GODDESS || c == DivineCategory.DEMON_GODDESS
                || c == DivineCategory.CONSTELLATION || c == DivineCategory.MYTHICAL_ENTITY;
    }
}
