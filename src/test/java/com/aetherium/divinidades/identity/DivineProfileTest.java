package com.aetherium.divinidades.identity;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DivineProfileTest {
    @Test void missingTraitsDefaultToFifty() {
        DivineProfile p = new DivineProfile("aelyra", "Aelyra", DivineCategory.GODDESS, "protección",
                Map.of(Trait.EMPATHY, 90), List.of("ayudar"), null, null, null, 100);
        assertEquals(90, p.trait(Trait.EMPATHY));
        assertEquals(50, p.trait(Trait.PRIDE));
        assertEquals(Trait.values().length, p.traits().size());
    }

    @Test void rejectsInvalidId() {
        assertThrows(IllegalArgumentException.class, () ->
                new DivineProfile("Mal ID", "X", DivineCategory.GOD, "", Map.of(), null, null, null, null, 0));
    }

    @Test void rejectsTraitOutOfRange() {
        assertThrows(IllegalArgumentException.class, () ->
                new DivineProfile("dios_x", "X", DivineCategory.GOD, "", Map.of(Trait.PRIDE, 101), null, null, null, null, 0));
    }

    @Test void rejectsNegativeWealth() {
        assertThrows(IllegalArgumentException.class, () ->
                new DivineProfile("dios_x", "X", DivineCategory.GOD, "", Map.of(), null, null, null, null, -1));
    }

    @Test void listsAndTraitsAreImmutable() {
        DivineProfile p = new DivineProfile("dios_x", "X", DivineCategory.DEMON_GOD, "", Map.of(), List.of("a"), null, null, null, 0);
        assertThrows(UnsupportedOperationException.class, () -> p.interests().add("b"));
        assertThrows(UnsupportedOperationException.class, () -> p.traits().put(Trait.PRIDE, 1));
    }

    @Test void parsesFromPlainMaps() {
        Map<String, Object> data = Map.of(
                "name", "Constelación Curiosa",
                "category", "constellation",
                "domain", "exploración",
                "traits", Map.of("curiosity", 95, "PRIDE", 20),
                "interests", List.of("mundos desconocidos", "  "),
                "wealth-ac", 5000);
        DivineProfile p = DivineProfile.fromMap("constelacion_curiosa", data);
        assertEquals(DivineCategory.CONSTELLATION, p.category());
        assertEquals(95, p.trait(Trait.CURIOSITY));
        assertEquals(20, p.trait(Trait.PRIDE));
        assertEquals(List.of("mundos desconocidos"), p.interests());
        assertEquals(5000L, p.wealthAc());
    }

    @Test void fromMapRejectsUnknownCategoryAndTrait() {
        assertThrows(IllegalArgumentException.class, () ->
                DivineProfile.fromMap("dios_x", Map.of("name", "X", "category", "TITAN")));
        assertThrows(IllegalArgumentException.class, () ->
                DivineProfile.fromMap("dios_x", Map.of("name", "X", "category", "GOD", "traits", Map.of("RAGE", 5))));
    }
}
