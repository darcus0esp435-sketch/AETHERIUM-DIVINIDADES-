package com.aetherium.divinidades.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MiniJsonTest {
    @Test void quotesSpecialCharacters() {
        assertEquals("\"a\\\"b\\n\"", MiniJson.quote("a\"b\n"));
    }

    @Test void extractsEscapedStrings() {
        String json = "{\"model\":\"x\",\"response\":\"Hola \\\"mundo\\\"\\nlinea \\u00e1\",\"done\":true}";
        assertEquals("Hola \"mundo\"\nlinea á", MiniJson.extractString(json, "response"));
    }

    @Test void returnsNullWhenMissingOrNotAString() {
        assertNull(MiniJson.extractString("{\"a\":1}", "response"));
        assertNull(MiniJson.extractString("{\"response\":123}", "response"));
    }
}
