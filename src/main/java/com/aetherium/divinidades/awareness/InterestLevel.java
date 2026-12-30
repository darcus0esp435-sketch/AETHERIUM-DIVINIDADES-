package com.aetherium.divinidades.awareness;

/** Estados de interés de una divinidad por un jugador. */
public enum InterestLevel {
    UNAWARE, CURIOSITY, OCCASIONAL_OBSERVATION, INTEREST, HIGH_INTEREST, FASCINATION, SPECIAL_BOND;

    public boolean atLeast(InterestLevel other) { return ordinal() >= other.ordinal(); }
}
