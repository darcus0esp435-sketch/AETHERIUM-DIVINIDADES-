package com.aetherium.divinidades.integration;

import java.util.UUID;

/** Puerta hacia AETHERIUM-CHARACTERS: títulos y progresión. Preparada para recompensas de títulos y experiencia. */
public interface CharactersGateway {
    boolean grantTitle(UUID player, String titleKey, String transactionId);
    boolean grantExperience(UUID player, long amount, String transactionId);
}
