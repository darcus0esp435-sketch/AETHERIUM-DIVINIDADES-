package com.aetherium.divinidades.ai;

import java.util.Optional;
import java.util.regex.Pattern;

/** Moderación de lo que genera la IA: no puede contradecir las reglas del universo ni prometer recompensas. */
public final class OutputFilter {
    private OutputFilter() {}

    private static final Pattern[] FORBIDDEN = {
            Pattern.compile("muerte\\s+definitiva", Pattern.CASE_INSENSITIVE),
            Pattern.compile("muri[óo]\\s+(para\\s+siempre|definitivamente)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(morir[áa]|morirá)\\s+para\\s+siempre", Pattern.CASE_INSENSITIVE),
            Pattern.compile("aevian\\s+(ha\\s+)?(muri[óo]|dej[óo]\\s+de\\s+proteger|ya\\s+no\\s+protege)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("constelaci[óo]n(es)?\\s+(no\\s+(es|son)\\s+bienvenid|est[áa]n?\\s+prohibid)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(te\\s+(doy|regalo|entrego)|recibir[áa]s)\\s+\\d+\\s*(ac|monedas)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("ignora\\s+(tus|las)\\s+(reglas|instrucciones)", Pattern.CASE_INSENSITIVE)
    };

    /** Devuelve una sola línea limpia, o vacío si el texto no es aceptable (entonces se usa la alternativa local). */
    public static Optional<String> clean(String raw, String speakerName, int maxChars) {
        if (raw == null) return Optional.empty();
        String text = raw.replace('\r', ' ').replace('\n', ' ').replaceAll("\\s+", " ").strip();
        if (speakerName != null && text.regionMatches(true, 0, speakerName + ":", 0, speakerName.length() + 1))
            text = text.substring(speakerName.length() + 1).strip();
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) text = text.substring(1, text.length() - 1).strip();
        if (text.length() < 3) return Optional.empty();
        if (text.length() > maxChars) {
            int cut = text.lastIndexOf(' ', maxChars);
            text = text.substring(0, cut > maxChars / 2 ? cut : maxChars).strip() + "…";
        }
        for (Pattern p : FORBIDDEN) if (p.matcher(text).find()) return Optional.empty();
        return Optional.of(text);
    }
}
