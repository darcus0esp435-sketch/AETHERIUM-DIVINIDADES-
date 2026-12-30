package com.aetherium.divinidades.ai;

import com.aetherium.divinidades.emotions.Mood;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PromptBuilderTest {
    @Test void favorDescriptionFollowsTheScore() {
        assertEquals("le tienes mucho aprecio y confianza", PromptBuilder.describeFavor(80));
        assertEquals("le tienes simpatía", PromptBuilder.describeFavor(30));
        assertEquals("todavía no tienes una opinión firme de él", PromptBuilder.describeFavor(0));
        assertEquals("desconfías de él", PromptBuilder.describeFavor(-40));
        assertEquals("lo detestas", PromptBuilder.describeFavor(-90));
    }

    @Test void privatePromptCarriesRulesMemoryAndHistory() {
        String prompt = PromptBuilder.privateReply(Profiles.plain("aelyra"), Mood.JOY, "Marta", 40,
                List.of("Marta: hola"), List.of("Marta derrotó a un dragón"));
        assertTrue(prompt.contains("Aelyra"));
        assertTrue(prompt.contains("Marta"));
        assertTrue(prompt.contains("nadie muere definitivamente"));
        assertTrue(prompt.contains("No prometas dinero ni objetos ni pactos"));
        assertTrue(prompt.contains("Marta derrotó a un dragón"));
        assertTrue(prompt.contains("Marta: hola"));
    }

    @Test void conversationPromptForbidsInventingFacts() {
        String prompt = PromptBuilder.conversationTurn(Profiles.plain("aelyra"), Mood.CALM, "Zephyr", "AETHERIUM",
                List.of("El jugador Marta derrotó a un enemigo poderoso"), List.of(), List.of());
        assertTrue(prompt.contains("No inventes hechos sobre jugadores"));
        assertTrue(prompt.contains("El jugador Marta derrotó a un enemigo poderoso"));
    }
}
