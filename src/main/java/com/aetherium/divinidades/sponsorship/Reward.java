package com.aetherium.divinidades.sponsorship;

import com.aetherium.divinidades.manifest.Icon;

/** Recompensa propuesta. costAc es lo que se descuenta del presupuesto de la divinidad. */
public record Reward(Kind kind, long costAc, String item, int amount, String displayName, Icon icon) {
    public enum Kind { AC, ITEM, BLESSING }

    /** Texto destacado en pantalla, por ejemplo «+1.000 AC» o «Manzana dorada × 1». */
    public String bigText() {
        return switch (kind) {
            case AC -> "+" + java.text.NumberFormat.getIntegerInstance(java.util.Locale.GERMANY).format(costAc) + " AC";
            case ITEM -> displayName + " × " + amount;
            case BLESSING -> displayName + " (" + amount + " s)";
        };
    }
}
