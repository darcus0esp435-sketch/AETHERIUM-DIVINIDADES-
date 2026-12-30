package com.aetherium.divinidades.ai;

import com.aetherium.divinidades.emotions.Mood;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.util.List;

/** Construye los prompts del motor local a partir de identidad, ánimo, memoria y hechos reales del servidor. */
public final class PromptBuilder {
    private PromptBuilder() {}

    public static String conversationTurn(DivineProfile speaker, Mood mood, String partnerName, String topic,
                                          List<String> facts, List<String> recentLines, List<String> memories) {
        StringBuilder sb = new StringBuilder(1200);
        sb.append("Eres ").append(speaker.displayName()).append(", ").append(speaker.category())
                .append(" del universo AETHERIUM. Dominio: ").append(blank(speaker.domain())).append(".\n");
        sb.append("Personalidad (0-100): ");
        for (Trait t : Trait.values()) sb.append(t).append('=').append(speaker.trait(t)).append(' ');
        sb.append("\nIntereses: ").append(speaker.interests()).append(". Disgustos: ").append(speaker.dislikes()).append(".\n");
        sb.append("Estado de ánimo actual: ").append(mood).append(".\n");
        sb.append("Reglas inquebrantables: Aevian protege la esencia de todas las divinidades y constelaciones; nadie muere "
                + "definitivamente, una derrota es una Caída Divina. Las constelaciones son visitantes bienvenidos. "
                + "No inventes hechos sobre jugadores: usa solo los hechos indicados. No prometas dinero ni objetos.\n");
        if (!memories.isEmpty()) sb.append("Recuerdos tuyos relevantes: ").append(String.join(" | ", memories)).append('\n');
        if (!facts.isEmpty()) sb.append("Hechos reales del servidor: ").append(String.join(" | ", facts)).append('\n');
        sb.append("Conversas con ").append(partnerName).append(" sobre: ").append(topic).append(".\n");
        if (!recentLines.isEmpty()) sb.append("Conversación hasta ahora:\n").append(String.join("\n", recentLines)).append('\n');
        sb.append("Responde como ").append(speaker.displayName()).append(" en español, en una o dos frases, con tu forma de hablar. "
                + "No uses comillas ni describas acciones. Respuesta:");
        return sb.toString();
    }

    /** Describe con palabras cómo siente la divinidad al jugador, a partir de la favorabilidad (-100 a 100). */
    public static String describeFavor(int favorability) {
        if (favorability >= 60) return "le tienes mucho aprecio y confianza";
        if (favorability >= 25) return "le tienes simpatía";
        if (favorability > -25) return "todavía no tienes una opinión firme de él";
        if (favorability > -60) return "desconfías de él";
        return "lo detestas";
    }

    public static String privateReply(DivineProfile speaker, Mood mood, String playerName, int favorability,
                                      List<String> history, List<String> memories) {
        StringBuilder sb = new StringBuilder(1200);
        sb.append("Eres ").append(speaker.displayName()).append(", ").append(speaker.category())
                .append(" del universo AETHERIUM. Dominio: ").append(blank(speaker.domain())).append(".\n");
        sb.append("Personalidad (0-100): ");
        for (Trait t : Trait.values()) sb.append(t).append('=').append(speaker.trait(t)).append(' ');
        sb.append("\nEstado de ánimo actual: ").append(mood).append(".\n");
        sb.append("Hablas en privado con el jugador ").append(playerName).append("; ").append(describeFavor(favorability)).append(".\n");
        sb.append("Reglas inquebrantables: Aevian protege la esencia de todas las divinidades; nadie muere definitivamente. "
                + "No prometas dinero ni objetos ni pactos: eso lo deciden los sistemas del servidor. No inventes hechos sobre el jugador.\n");
        if (!memories.isEmpty()) sb.append("Lo que recuerdas de él: ").append(String.join(" | ", memories)).append('\n');
        if (!history.isEmpty()) sb.append("Conversación hasta ahora:\n").append(String.join("\n", history)).append('\n');
        sb.append("Responde como ").append(speaker.displayName()).append(" en español, en una o dos frases, con tu forma de hablar. "
                + "No uses comillas ni describas acciones. Respuesta:");
        return sb.toString();
    }

    private static String blank(String s) { return s == null || s.isBlank() ? "sin definir" : s; }
}
