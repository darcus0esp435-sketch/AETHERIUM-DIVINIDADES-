package com.aetherium.divinidades.integration;

import java.util.UUID;

/**
 * Puerta hacia AETHERIUM-ECONOMY. El módulo de economía registra su implementación en el ServicesManager de Bukkit.
 * El saldo de un jugador solo se modifica a través de esta interfaz, nunca directamente. transactionId es la clave
 * de idempotencia: repetir una llamada con el mismo identificador no debe abonar dos veces.
 */
public interface EconomyGateway {
    enum Result { OK, DUPLICATE, UNAVAILABLE, REJECTED }

    Result deposit(UUID player, long amountAc, String transactionId, String reason);
}
