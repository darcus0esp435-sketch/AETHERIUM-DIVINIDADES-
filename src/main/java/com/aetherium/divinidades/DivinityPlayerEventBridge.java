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
}
