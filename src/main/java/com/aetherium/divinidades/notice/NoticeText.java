package com.aetherium.divinidades.notice;

import com.aetherium.divinidades.ai.LocalLineGenerator;
import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.bonds.PactTerms;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.social.FactText;
import com.aetherium.divinidades.sponsorship.Reward;

/** Redacta lo que dice la divinidad en cada aviso, con su forma de hablar. */
public final class NoticeText {
    private NoticeText() {}

    public static String rewardPhrase(Reward r) {
        return switch (r.kind()) {
            case AC -> r.costAc() + " AC";
            case ITEM -> r.displayName() + (r.amount() > 1 ? " x" + r.amount() : "");
            case BLESSING -> "mi bendición (" + r.amount() + " s)";
        };
    }

    /** Mensaje de un regalo. reason tiene la forma «TIPO: detalle» (lo que motivó el regalo). */
    public static String gift(DivineProfile p, Reward reward, String reason) {
        String what = rewardPhrase(reward);
        String seen = seen(reason);
        String offer = switch (LocalLineGenerator.styleOf(p)) {
            case PROUD -> "No es caridad: reconozco tu valor. Acepta " + what + ".";
            case CURIOUS -> "Me intrigas, viajero. Quiero ver qué haces con " + what + ". ¿Lo aceptas?";
            case GENTLE -> "Quiero ayudarte. Acepta " + what + ", por favor.";
            case MOCKING -> "Me divertiste tanto que te debo algo. Toma " + what + ", si te atreves.";
            case NOSTALGIC -> "Hace tiempo alguien me honró así. Recibe " + what + ", que no se pierda.";
            case WISE -> "Todo esfuerzo merece apoyo. Que " + what + " te sirva en tu camino.";
            case PLAIN -> "Te envío " + what + " para ayudarte. ¿Lo aceptas?";
        };
        return seen.isEmpty() ? offer : seen + " " + offer;
    }

    /** Mensaje de un favor pedido por la divinidad. */
    public static String favor(DivineProfile p, String description, long days) {
        String ask = switch (LocalLineGenerator.styleOf(p)) {
            case PROUD -> "Te encargo algo digno de tu valor:";
            case CURIOUS -> "Tengo curiosidad por algo y tú puedes ayudarme:";
            case GENTLE -> "¿Podrías hacerme un favor?";
            case MOCKING -> "Me debes una diversión. Cumple esto:";
            case NOSTALGIC -> "Hace tiempo alguien me ayudó así. ¿Lo harías tú?";
            case WISE -> "Hay algo que convendría hacer:";
            case PLAIN -> "Necesito que me ayudes:";
        };
        return ask + " " + description + " Tienes " + days + " días.";
    }

    private static String seen(String reason) {
        if (reason == null) return "";
        int colon = reason.indexOf(':');
        String type = (colon < 0 ? reason : reason.substring(0, colon)).trim();
        try { return "Vi cómo " + FactText.actionToPlayer(ObservationType.valueOf(type)) + "."; }
        catch (IllegalArgumentException ex) { return ""; }
    }

    /** Mensaje de una propuesta de servicio (pacto). */
    public static String pact(DivineProfile p, PactTerms terms) {
        String call = switch (LocalLineGenerator.styleOf(p)) {
            case PROUD -> "Has llamado mi atención, mortal. Si quieres servirme, demuéstralo.";
            case CURIOUS -> "Tu camino me intriga. ¿Quieres servirme y mostrarme tu mundo?";
            case GENTLE -> "Me interesas. ¿Quieres servirme y caminar a mi lado?";
            case MOCKING -> "Me entretienes. ¿Quieres servirme? Prometo que será divertido.";
            case NOSTALGIC -> "Hace mucho que nadie me sirve. ¿Quieres hacerlo tú?";
            case WISE -> "Veo en ti algo valioso. ¿Quieres servirme?";
            case PLAIN -> "Me he interesado en ti. ¿Quieres servirme?";
        };
        return call + " Te pido: " + lowerFirst(terms.obligations()) + ".";
    }

    private static String lowerFirst(String s) {
        return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
