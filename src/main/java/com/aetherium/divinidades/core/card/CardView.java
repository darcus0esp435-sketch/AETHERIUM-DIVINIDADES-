package com.aetherium.divinidades.core.card;

import java.util.List;
import java.util.Map;

/**
 * Datos de la ficha de una divinidad, independientes de cómo se dibuje: el visor de inventario de este plugin
 * o una pantalla propia del cliente pueden presentarla igual.
 */
public record CardView(String entityId, String name, String heading, String domainLine, List<String> statusLines,
                       String lore, String portraitKey, Map<CardAction, Button> buttons) {
    public record Button(boolean enabled, String hint) {}

    public boolean enabled(CardAction action) {
        Button b = buttons.get(action);
        return b != null && b.enabled();
    }
}
