package com.aetherium.divinidades.identity;

import java.util.Map;

/** Datos de la ficha de una divinidad (epíteto, historia y retrato). Son opcionales y no afectan a su personalidad. */
public record CardInfo(String epithet, String lore, String portrait) {
    public static final CardInfo EMPTY = new CardInfo("", "", "");

    public CardInfo {
        epithet = epithet == null ? "" : epithet.trim();
        lore = lore == null ? "" : lore.trim();
        portrait = portrait == null ? "" : portrait.trim().toLowerCase(java.util.Locale.ROOT);
        if (!portrait.isEmpty() && !portrait.matches("[a-z0-9_.-]{1,64}"))
            throw new IllegalArgumentException("Retrato inválido (usa minúsculas, números, _ . -): " + portrait);
    }

    public static CardInfo fromMap(Object raw) {
        if (!(raw instanceof Map<?, ?> m)) return EMPTY;
        return new CardInfo(text(m.get("epithet")), text(m.get("lore")), text(m.get("portrait")));
    }

    private static String text(Object o) { return o == null ? "" : String.valueOf(o); }
}
