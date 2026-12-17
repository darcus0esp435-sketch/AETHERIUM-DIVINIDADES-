package com.aetherium.divinidades;

import java.util.Map;
import java.util.UUID;

/** Typed event adapter for economy, portals, rifts and civilization diplomacy. */
public final class DivinityWorldEventBridge {
    public enum EventKind {
        MARKET_PURCHASE, MARKET_SALE, PORTAL_TRAVEL, RIFT_CONTRIBUTION,
        DIPLOMATIC_TREATY, CIVILIZATION_AID
    }

    private final DivinityPlayerEventBridge events;

    public DivinityWorldEventBridge(DivinityPlayerEventBridge events) {
        this.events = java.util.Objects.requireNonNull(events);
    }

    public DivinityRelationshipService.Relationship record(
            String entityId, UUID playerId, EventKind kind, Map<String, String> details) {
        if (kind == null) throw new IllegalArgumentException("Tipo de acontecimiento requerido.");
        Map<String, String> safeDetails = details == null ? Map.of() : Map.copyOf(details);
        return events.remember(entityId, playerId, kind.name(), safeDetails, System.currentTimeMillis());
    }

    public DivinityRelationshipService.Relationship marketPurchase(
            String entityId, UUID playerId, String shopId, String item, long amountAc) {
        return record(entityId, playerId, EventKind.MARKET_PURCHASE,
                Map.of("shop", require(shopId), "item", require(item), "amount_ac", positive(amountAc)));
    }

    public DivinityRelationshipService.Relationship portalTravel(
            String entityId, UUID playerId, String portalId, String destinationWorld) {
        return record(entityId, playerId, EventKind.PORTAL_TRAVEL,
                Map.of("portal", require(portalId), "destination", require(destinationWorld)));
    }

    public DivinityRelationshipService.Relationship riftContribution(
            String entityId, UUID playerId, String riftId, long contribution) {
        return record(entityId, playerId, EventKind.RIFT_CONTRIBUTION,
                Map.of("rift", require(riftId), "contribution", positive(contribution)));
    }

    public DivinityRelationshipService.Relationship diplomaticTreaty(
            String entityId, UUID playerId, String civilizationA, String civilizationB, String treaty) {
        return record(entityId, playerId, EventKind.DIPLOMATIC_TREATY,
                Map.of("civilization_a", require(civilizationA), "civilization_b", require(civilizationB),
                        "treaty", require(treaty)));
    }

    private static String require(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Detalle de evento requerido.");
        return value;
    }
    private static String positive(long value) {
        if (value <= 0) throw new IllegalArgumentException("La cantidad debe ser positiva.");
        return Long.toString(value);
    }
}
