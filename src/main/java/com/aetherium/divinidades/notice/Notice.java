package com.aetherium.divinidades.notice;

import java.util.UUID;

/** Un aviso de una divinidad a un jugador que pide una respuesta: aceptar o rechazar. */
public record Notice(String id, String entityId, UUID playerId, Kind kind, String title, String message,
                     String payload, Status status, long createdAt, long expiresAt) {
    public enum Kind { GIFT, PACT, FAVOR }
    public enum Status { PENDING, ACCEPTED, REJECTED, EXPIRED }
}
