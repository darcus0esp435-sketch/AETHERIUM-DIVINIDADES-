package com.aetherium.divinidades.bonds;

/** Tipos de hechos que construyen (o dañan) la favorabilidad. sign: +1 suma, -1 resta. */
public enum FavorKind {
    PACT_KEPT(1, 12, 90), PACT_BROKEN(-1, 25, 365), GIFT_RECEIVED(1, 4, 60), OFFERING(1, 4, 60),
    FAVOR_DONE(1, 8, 90), FAVOR_FAILED(-1, 6, 120), HELP(1, 5, 60), CONVERSATION(1, 2, 30),
    SHARED_EVENT(1, 3, 60), PLEASED(1, 4, 60), DISPLEASED(-1, 5, 120);

    private final int sign;
    private final int baseWeight;
    private final int halfLifeDays;

    FavorKind(int sign, int baseWeight, int halfLifeDays) {
        this.sign = sign; this.baseWeight = baseWeight; this.halfLifeDays = halfLifeDays;
    }
    public int sign() { return sign; }
    public int baseWeight() { return baseWeight; }
    public int halfLifeDays() { return halfLifeDays; }
}
