package com.aetherium.divinidades.awareness;

import java.util.Objects;
import java.util.UUID;

/** Un acontecimiento real del servidor protagonizado por un jugador. significance va de 1 a 10. */
public record Observation(UUID playerId, String playerName, ObservationType type, String detail, int significance, long at) {
    public Observation {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(type, "type");
        playerName = playerName == null ? "" : playerName;
        detail = detail == null ? "" : detail;
        significance = Math.max(1, Math.min(10, significance));
    }
}
