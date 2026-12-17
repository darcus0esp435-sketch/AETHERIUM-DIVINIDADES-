package com.aetherium.divinidades;

import java.util.*;

/**
 * Relationship memory for divine entities. Scores are bounded metadata, not a
 * replacement for personality, consent, narrative memory, or Aevian's protection.
 */
public final class DivinityRelationshipService {
    public enum Feeling { TRUST, AFFECTION, RESPECT, RIVALRY, RESENTMENT, FEAR }
    public record MemoryEvent(String id, String entityId, UUID playerId, String event,
                              long occurredAt, Map<String, String> details) {
        public MemoryEvent {
            Objects.requireNonNull(id); Objects.requireNonNull(entityId);
            Objects.requireNonNull(playerId); Objects.requireNonNull(event);
            details = details == null ? Map.of() : Map.copyOf(details);
        }
    }
    public record Relationship(Map<Feeling, Integer> values, List<MemoryEvent> memories) {
        public Relationship {
            values = Map.copyOf(values);
            memories = List.copyOf(memories);
        }
    }

    private final Map<String, Relationship> relationships = new HashMap<>();

    public synchronized Relationship record(String entityId, UUID playerId, MemoryEvent event,
                                             Feeling feeling, int change) {
        if (entityId == null || entityId.isBlank() || playerId == null || event == null || feeling == null)
            throw new IllegalArgumentException("Relación y memoria incompletas.");
        String key = entityId + ":" + playerId;
        Relationship old = relationships.getOrDefault(key, new Relationship(Map.of(), List.of()));
        EnumMap<Feeling, Integer> scores = new EnumMap<>(Feeling.class);
        scores.putAll(old.values());
        scores.put(feeling, Math.max(-100, Math.min(100, scores.getOrDefault(feeling, 0) + change)));
        List<MemoryEvent> memories = new ArrayList<>(old.memories());
        memories.add(event);
        if (memories.size() > 500) memories.remove(0);
        Relationship updated = new Relationship(scores, memories);
        relationships.put(key, updated);
        return updated;
    }

    public synchronized Relationship get(String entityId, UUID playerId) {
        return relationships.getOrDefault(entityId + ":" + playerId,
                new Relationship(Map.of(), List.of()));
    }
}
