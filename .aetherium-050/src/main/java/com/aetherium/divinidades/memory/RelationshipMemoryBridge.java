package com.aetherium.divinidades.memory;

import com.aetherium.divinidades.DivinityRelationshipService.MemoryEvent;

import java.sql.SQLException;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/** Traduce los recuerdos del servicio de relaciones (YAML) a episodios de la base de datos. Es idempotente. */
public final class RelationshipMemoryBridge {
    private RelationshipMemoryBridge() {}

    public static boolean store(DivineMemoryStore store, MemoryEvent event) throws SQLException {
        return store.addEpisode(event.entityId(), event.playerId().toString(), event.event(),
                describe(event), importanceOf(event.event()), event.occurredAt(), event.id());
    }

    /** Importa recuerdos existentes. Devuelve cuántos eran nuevos. */
    public static int importAll(DivineMemoryStore store, Collection<MemoryEvent> events) throws SQLException {
        int imported = 0;
        for (MemoryEvent event : events) if (store(store, event)) imported++;
        return imported;
    }

    public static int importanceOf(String kind) {
        switch (kind) {
            case "DIPLOMATIC_EVENT": return 6;
            case "RIFT_CONTRIBUTION": return 5;
            case "MARKET_PURCHASE":
            case "MARKET_SALE":
            case "PORTAL_TRAVEL": return 3;
            default: return 4;
        }
    }

    static String describe(MemoryEvent event) {
        StringBuilder sb = new StringBuilder(event.event());
        Map<String, String> sorted = new TreeMap<>(event.details());
        if (!sorted.isEmpty()) {
            sb.append(':');
            boolean first = true;
            for (Map.Entry<String, String> d : sorted.entrySet()) {
                sb.append(first ? " " : ", ").append(d.getKey()).append('=').append(d.getValue());
                first = false;
            }
        }
        return sb.toString();
    }
}
