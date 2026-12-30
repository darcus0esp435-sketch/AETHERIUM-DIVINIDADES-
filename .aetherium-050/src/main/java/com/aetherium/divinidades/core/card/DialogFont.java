package com.aetherium.divinidades.core.card;

import java.util.ArrayList;
import java.util.List;

/**
 * Fuente de ancho fijo del resource pack para escribir el texto de los cuadros de diálogo. Cada carácter avanza exactamente
 * ADVANCE píxeles, así se puede colocar y retroceder sin medir. El juego de caracteres lo lee tools/make_card_assets.py de
 * esta misma clase.
 */
public final class DialogFont {
    public static final String CHARSET = " !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~áéíóúüñÁÉÍÓÚÜÑ¿¡«»…·—–°×€";
    public static final int ADVANCE = 5;
    public static final int LINE_PITCH = 7;
    public static final int FIRST_TOP = 22;
    public static final int LINES = 7;
    public static final int PANEL_X = 68;
    public static final int PANEL_CHARS = 20;
    public static final int TITLE_X = 14;
    public static final int TITLE_CHARS = 28;

    private DialogFont() {}

    /** Nombre de la fuente del pack para una línea: -1 es la franja del título, 0..LINES-1 las líneas del cuadro. */
    public static String fontName(int slot) { return slot < 0 ? "dialog_t" : "dialog_" + slot; }

    /** Deja solo caracteres que la fuente puede dibujar. */
    public static String sanitize(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            char m = switch (c) {
                case '\u2018', '\u2019' -> '\'';
                case '\u201C', '\u201D' -> '"';
                case '\n', '\r', '\t' -> ' ';
                default -> c;
            };
            sb.append(CHARSET.indexOf(m) >= 0 ? m : '?');
        }
        return sb.toString();
    }

    public static String fit(String text, int maxChars) {
        String clean = sanitize(text).strip();
        return clean.length() <= maxChars ? clean : clean.substring(0, Math.max(0, maxChars - 1)).stripTrailing() + "…";
    }

    /** Reparte el texto en líneas de como máximo maxChars caracteres, sin cortar palabras (salvo si una sola no cabe). */
    public static List<String> wrap(String text, int maxChars) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String raw : sanitize(text).split("\\s+")) {
            String word = raw;
            while (word.length() > maxChars) {
                if (line.length() > 0) { lines.add(line.toString()); line.setLength(0); }
                lines.add(word.substring(0, maxChars));
                word = word.substring(maxChars);
            }
            if (word.isEmpty()) continue;
            if (line.length() > 0 && line.length() + 1 + word.length() > maxChars) { lines.add(line.toString()); line.setLength(0); }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }

    /** Limita a maxLines líneas; si sobra texto, la última termina en «…». */
    public static List<String> limit(List<String> lines, int maxLines) {
        if (lines.size() <= maxLines) return lines;
        List<String> out = new ArrayList<>(lines.subList(0, maxLines));
        String last = out.get(maxLines - 1);
        out.set(maxLines - 1, last.length() >= PANEL_CHARS ? last.substring(0, PANEL_CHARS - 1) + "…" : last + "…");
        return out;
    }
}
