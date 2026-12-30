package com.aetherium.divinidades.sponsorship;

import java.util.Optional;

/** Límites configurables que evitan abusos y bucles de recompensas. Función pura: recibe contadores y devuelve el motivo del rechazo. */
public final class SponsorshipValidator {
    public record Limits(long pairCooldownMillis, int maxPerPlayerPerDay, int maxPerEntityPerDay, long maxRewardAc) {}
    public record Counts(long pairInCooldown, long playerToday, long entityToday) {}

    private SponsorshipValidator() {}

    public static Optional<String> denialReason(Limits limits, Counts counts, Reward reward) {
        if (reward.costAc() <= 0) return Optional.of("recompensa sin valor");
        if (reward.costAc() > limits.maxRewardAc()) return Optional.of("supera el máximo por recompensa");
        if (counts.pairInCooldown() > 0) return Optional.of("esta divinidad ya patrocinó a este jugador hace poco");
        if (counts.playerToday() >= limits.maxPerPlayerPerDay()) return Optional.of("el jugador alcanzó su límite diario de patrocinios");
        if (counts.entityToday() >= limits.maxPerEntityPerDay()) return Optional.of("la divinidad alcanzó su límite diario de patrocinios");
        return Optional.empty();
    }
}
