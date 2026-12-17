package com.aetherium.divinidades;

import java.util.Map;
import java.util.UUID;

/** Adapter for other AETHERIUM plugins to record meaningful player events without fabricating affection. */
public final class DivinityPlayerEventBridge {
    private final DivinityRelationshipService relationships;
    public DivinityPlayerEventBridge(DivinityRelationshipService relationships) { this.relationships=relationships; }

    public DivinityRelationshipService.Relationship remember(String entityId, UUID playerId,
            String eventType, Map<String,String> details, long occurredAt) {
        if(eventType==null || !eventType.matches("[A-Z0-9_]{2,64}"))
            throw new IllegalArgumentException("Tipo de evento inválido.");
        String id=UUID.randomUUID().toString();
        var memory=new DivinityRelationshipService.MemoryEvent(id,entityId,playerId,eventType,
                occurredAt<=0?System.currentTimeMillis():occurredAt,details);
        // A remembered action is not automatically a positive or negative relationship change.
        return relationships.record(entityId,playerId,memory,
                DivinityRelationshipService.Feeling.RESPECT,0);
    }
    public DivinityRelationshipService.Relationship rememberMarketPurchase(String entityId, UUID playerId,
            String shopId, String item, long quantity, long totalAc) {
        if (quantity <= 0 || totalAc < 0) throw new IllegalArgumentException("Compra inválida.");
        return remember(entityId, playerId, "MARKET_PURCHASE",
                Map.of("shop_id", safe(shopId), "item", safe(item),
                        "quantity", Long.toString(quantity), "total_ac", Long.toString(totalAc)), 0L);
    }

    public DivinityRelationshipService.Relationship rememberPortalTravel(String entityId, UUID playerId,
            String portalId, String destinationWorld) {
        return remember(entityId, playerId, "PORTAL_TRAVEL",
                Map.of("portal_id", safe(portalId), "destination_world", safe(destinationWorld)), 0L);
    }

    public DivinityRelationshipService.Relationship rememberRiftContribution(String entityId, UUID playerId,
            String riftId, int contribution) {
        if (contribution <= 0) throw new IllegalArgumentException("Contribución inválida.");
        return remember(entityId, playerId, "RIFT_CONTRIBUTION",
                Map.of("rift_id", safe(riftId), "points", Integer.toString(contribution)), 0L);
    }

    public DivinityRelationshipService.Relationship rememberDiplomaticEvent(String entityId, UUID playerId,
            String treatyId, String event) {
        return remember(entityId, playerId, "DIPLOMATIC_EVENT",
                Map.of("treaty_id", safe(treatyId), "event", safe(event)), 0L);
    }

    private static String safe(String value) {
        if (value == null || value.isBlank() || value.length() > 128)
            throw new IllegalArgumentException("Detalle de memoria inválido.");
        return value;
    }
}
