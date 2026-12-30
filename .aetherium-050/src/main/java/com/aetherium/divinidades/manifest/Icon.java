package com.aetherium.divinidades.manifest;

/** Iconos del resource pack (assets/aetherium/textures/gui/divinities/...). Cada uno tiene un glifo en la fuente aetherium:divinities. */
public enum Icon {
    OBSERVATION("behavior"), MOCKERY("behavior"), INTEREST("behavior"), SURPRISE("behavior"), ANGER("behavior"), AMUSEMENT("behavior"),
    PACT("relationships"), INVITATION("relationships"), BOND("relationships"), RUPTURE("relationships"), RIVALRY("relationships"), RECOGNITION("relationships"),
    GIFT("rewards"), AC_COINS("rewards"), CONSUMABLE("rewards"), WEAPON("rewards"), BLESSING("rewards"), CURSE("rewards");

    private final String folder;
    Icon(String folder) { this.folder = folder; }

    public String folder() { return folder; }
    public String file() { return name().toLowerCase(java.util.Locale.ROOT); }
    /** Carácter de uso privado asignado a este icono en la fuente. */
    public char glyph() { return (char) (0xE000 + ordinal()); }
    /** Ruta de la textura dentro del resource pack, relativa a assets/aetherium/textures/. */
    public String texturePath() { return "gui/divinities/" + folder + "/" + file() + ".png"; }
}
