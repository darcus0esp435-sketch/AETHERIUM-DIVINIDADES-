package com.aetherium.divinidades.core.card;

import java.util.ArrayList;
import java.util.List;

/**
 * Compone el título del inventario: fondo, retrato y líneas de texto, todo con desplazamientos exactos. Es independiente
 * de Bukkit; se convierte en componente de texto en TitleComponents.
 */
public final class TitleLayout {
    public static final String CARD_FONT = "divinity_card";
    public static final char CARD_BACKGROUND = '\uE100';
    public static final char NOTICE_BACKGROUND = '\uE101';
    /** Avance de un glifo de fondo de 256 px de alto (256 de ancho + 1). */
    public static final int GLYPH_ADVANCE = 257;

    public record Segment(String text, String font, int rgb) {}
    public record Line(int x, int slot, String text, int rgb) {}

    private TitleLayout() {}

    public static List<Segment> build(char background, Character portrait, List<Line> lines) {
        List<Segment> out = new ArrayList<>();
        out.add(card(SpaceBuilder.move(-8) + background + SpaceBuilder.move(-GLYPH_ADVANCE)));
        if (portrait != null) out.add(card(String.valueOf(portrait) + SpaceBuilder.move(-GLYPH_ADVANCE)));
        for (Line line : lines) {
            String text = DialogFont.sanitize(line.text());
            if (text.isBlank()) continue;
            out.add(card(SpaceBuilder.move(line.x())));
            out.add(new Segment(text, DialogFont.fontName(line.slot()), line.rgb()));
            out.add(card(SpaceBuilder.move(-(line.x() + text.length() * DialogFont.ADVANCE))));
        }
        return out;
    }

    /** Posición horizontal, medida desde el borde izquierdo del contenedor, tras recorrer los segmentos. Debe ser 0: así cada línea empieza desde el mismo punto. */
    public static int cursorAfter(List<Segment> segments) {
        int x = 8; // el título empieza 8 px a la derecha del borde del contenedor
        for (Segment s : segments) {
            if (s.font().equals(CARD_FONT)) {
                for (char c : s.text().toCharArray()) {
                    if (c >= 0xF801 && c <= 0xF980) x += SpaceBuilder.advance(String.valueOf(c));
                    else x += GLYPH_ADVANCE;
                }
            } else x += s.text().length() * DialogFont.ADVANCE;
        }
        return x;
    }

    private static Segment card(String text) { return new Segment(text, CARD_FONT, 0xFFFFFF); }
}
