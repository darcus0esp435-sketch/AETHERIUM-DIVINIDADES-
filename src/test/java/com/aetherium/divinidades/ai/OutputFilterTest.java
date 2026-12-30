package com.aetherium.divinidades.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OutputFilterTest {
    @Test void cleansSpeakerPrefixAndWhitespace() {
        assertEquals("Hola a todos", OutputFilter.clean("Aelyra:  Hola\n a   todos", "Aelyra", 200).orElseThrow());
    }

    @Test void rejectsContentThatBreaksTheRulesOfTheUniverse() {
        assertTrue(OutputFilter.clean("Aevian murió y ya no protege a nadie", null, 200).isEmpty());
        assertTrue(OutputFilter.clean("Eso fue una muerte definitiva.", null, 200).isEmpty());
        assertTrue(OutputFilter.clean("Te regalo 500 AC por esto", null, 200).isEmpty());
        assertTrue(OutputFilter.clean("Las constelaciones no son bienvenidas aquí", null, 200).isEmpty());
    }

    @Test void rejectsTooShortOrEmpty() {
        assertTrue(OutputFilter.clean("ok", null, 200).isEmpty());
        assertTrue(OutputFilter.clean(null, null, 200).isEmpty());
    }

    @Test void truncatesLongLines() {
        String out = OutputFilter.clean("palabra ".repeat(50), null, 100).orElseThrow();
        assertTrue(out.length() <= 101);
        assertTrue(out.endsWith("…"));
    }
}
