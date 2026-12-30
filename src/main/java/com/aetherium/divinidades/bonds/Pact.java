package com.aetherium.divinidades.bonds;

/** Un pacto es una relación y un compromiso, no una bonificación: tiene condiciones, beneficios, obligaciones y consecuencias. */
public record Pact(String id, String grantorId, String recipientKind, String recipientId, long createdAt,
                   long activatedAt, long expiresAt, long durationMillis, Status status, String conditions,
                   String benefits, String obligations, String breachConsequence, int revision, String renewsId) {
    public enum Status { PROPOSED, NEGOTIATING, ACTIVE, REJECTED, COMPLETED, BROKEN, EXPIRED, CANCELLED }

    public boolean isOpen() { return status == Status.PROPOSED || status == Status.NEGOTIATING || status == Status.ACTIVE; }
    public boolean permanent() { return durationMillis <= 0; }
}
