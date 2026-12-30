package com.aetherium.divinidades.social;

import com.aetherium.divinidades.awareness.DivineAwareness.StoredObservation;
import com.aetherium.divinidades.awareness.ObservationType;

/** Redacta en español los hechos reales del servidor para que las conversaciones nunca contradigan lo ocurrido. */
public final class FactText {
    private FactText() {}

    public static String action(ObservationType type) {
        return switch (type) {
            case BOSS_DEFEATED -> "derrotó a un enemigo poderoso";
            case REPEATED_DEFEAT -> "ha sido derrotado repetidamente";
            case SURVIVED_DANGER -> "sobrevivió a una situación peligrosa";
            case DISCOVERED_PLACE -> "descubrió un lugar desconocido";
            case EXTRAORDINARY_ITEM -> "consiguió un objeto extraordinario";
            case FEAT -> "realizó una hazaña";
            case HELPED_OTHERS -> "ayudó a otros";
            case PACT_BETRAYED -> "traicionó un pacto";
            case OFFERING_MADE -> "realizó una ofrenda";
            case FACED_SUPERIOR -> "se enfrentó a una criatura superior";
            case EXPLORED_WORLD -> "exploró otro mundo";
            case RIFT_PARTICIPATION -> "participó en una Grieta";
            case FUNNY_EVENT -> "hizo algo inesperado y divertido";
        };
    }

    /** La misma acción dicha a quien la realizó (segunda persona), para hablarle directamente. */
    public static String actionToPlayer(ObservationType type) {
        return switch (type) {
            case BOSS_DEFEATED -> "derrotaste a un enemigo poderoso";
            case REPEATED_DEFEAT -> "caías una y otra vez y volvías a levantarte";
            case SURVIVED_DANGER -> "sobreviviste a una situación peligrosa";
            case DISCOVERED_PLACE -> "descubriste un lugar desconocido";
            case EXTRAORDINARY_ITEM -> "conseguiste un objeto extraordinario";
            case FEAT -> "realizaste una hazaña";
            case HELPED_OTHERS -> "ayudaste a otros";
            case PACT_BETRAYED -> "traicionaste un pacto";
            case OFFERING_MADE -> "hiciste una ofrenda";
            case FACED_SUPERIOR -> "te enfrentaste a una criatura superior";
            case EXPLORED_WORLD -> "exploraste otro mundo";
            case RIFT_PARTICIPATION -> "participaste en una Grieta";
            case FUNNY_EVENT -> "hiciste algo inesperado y divertido";
        };
    }

    public static String describe(StoredObservation o) {
        String detail = o.detail().isBlank() || o.detail().startsWith("[chat]") ? "" : " (" + o.detail() + ")";
        return "El jugador " + o.playerName() + " " + action(o.type()) + detail;
    }
}
