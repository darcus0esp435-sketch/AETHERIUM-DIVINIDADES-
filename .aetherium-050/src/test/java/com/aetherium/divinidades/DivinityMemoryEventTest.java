package com.aetherium.divinidades;

import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class DivinityMemoryEventTest {
    @Test void memoryDetailsAreImmutable() {
        var details = new java.util.HashMap<String, String>();
        details.put("topic", "promise");
        var event = new DivinityRelationshipService.MemoryEvent("event-1", "constellation_sword",
                UUID.randomUUID(), "PRIVATE_MESSAGE", 100L, details);
        details.put("topic", "changed");
        assertEquals("promise", event.details().get("topic"));
        assertThrows(UnsupportedOperationException.class, () -> event.details().put("x", "y"));
    }
}