package com.aetherium.divinidades.core;

import com.aetherium.divinidades.core.card.CardAction;
import com.aetherium.divinidades.core.card.CardView;
import com.aetherium.divinidades.core.card.DialogFont;
import com.aetherium.divinidades.core.card.DialogLines;
import com.aetherium.divinidades.core.card.SpaceBuilder;
import com.aetherium.divinidades.core.card.TitleLayout;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DialogTextTest {
    @Test void spacesAddUpExactly() {
        for (int px : new int[]{0, 1, 5, 8, 100, 257, -1, -8, -257, 300, -300})
            assertEquals(px, SpaceBuilder.advance(SpaceBuilder.move(px)));
        assertEquals("\uF880\uF880\uF801", SpaceBuilder.move(-257));
        assertEquals("\uF808", SpaceBuilder.move(-8));
        assertThrows(IllegalArgumentException.class, () -> SpaceBuilder.advance("a"));
    }

    @Test void onlyDrawableCharactersSurvive() {
        assertEquals("Constelación de la Vida ¿Qué? ¡Hola!", DialogFont.sanitize("Constelación de la Vida ¿Qué? ¡Hola!"));
        assertEquals("a ' b \" c ?", DialogFont.sanitize("a \u2019 b \u201C c \u4E2D"));
        assertEquals("a b c", DialogFont.sanitize("a\nb\tc"));
        for (char c : "áéíóúüñÁÉÍÓÚÜÑ".toCharArray()) assertTrue(DialogFont.CHARSET.indexOf(c) >= 0, "falta " + c);
        assertTrue(DialogFont.CHARSET.length() <= 128);
        assertEquals(DialogFont.CHARSET.length(), DialogFont.CHARSET.chars().distinct().count());
    }

    @Test void wrappingNeverExceedsTheBoxWidth() {
        List<String> lines = DialogFont.wrap("Vi cómo derrotaste a un enemigo poderoso. Quiero ayudarte. Acepta 150 AC, por favor.", 20);
        assertEquals(List.of("Vi cómo derrotaste a", "un enemigo poderoso.", "Quiero ayudarte.", "Acepta 150 AC, por", "favor."), lines);
        for (String l : DialogFont.wrap("Supercalifragilisticoespialidoso y otra palabra", 20)) assertTrue(l.length() <= 20, l);
        assertEquals("Hola…", DialogFont.fit("Hola mundo cruel", 5));
        List<String> limited = DialogFont.limit(List.of("uno", "dos", "tres"), 2);
        assertEquals(2, limited.size());
        assertTrue(limited.get(1).endsWith("…"));
    }

    @Test void titleLayoutReturnsTheCursorToTheStartAfterEveryLine() {
        List<TitleLayout.Segment> segs = TitleLayout.build(TitleLayout.NOTICE_BACKGROUND, 'Z',
                List.of(new TitleLayout.Line(14, -1, "Regalo divino", 0xD8B25A), new TitleLayout.Line(68, 0, "Khanae", 0xFFFFFF),
                        new TitleLayout.Line(68, 1, "Vi cómo derrotaste a", 0xFFFFFF), new TitleLayout.Line(68, 2, "  ", 0xFFFFFF)));
        // Tras el fondo, el retrato y cada línea, el cursor vuelve al borde izquierdo del contenedor (x = 0).
        assertEquals(0, TitleLayout.cursorAfter(segs));
        assertEquals(TitleLayout.CARD_FONT, segs.get(0).font());
        assertTrue(segs.get(0).text().contains(String.valueOf(TitleLayout.NOTICE_BACKGROUND)));
        assertTrue(segs.stream().anyMatch(s -> s.font().equals("dialog_t") && s.text().equals("Regalo divino")));
        assertTrue(segs.stream().anyMatch(s -> s.font().equals("dialog_1")));
        assertFalse(segs.stream().anyMatch(s -> s.font().equals("dialog_2")), "las líneas en blanco no se dibujan");
    }

    @Test void cardPanelFitsSevenLinesAndKeepsTheNameFirst() {
        Map<CardAction, CardView.Button> buttons = new EnumMap<>(CardAction.class);
        CardView view = new CardView("khanae", "Khanae", "Khanae, Constelación de la Vida", "Vida",
                List.of("Patrocinio por desbloquear", "Sello: requiere patrocinio", "Enfriamiento: ninguno"),
                "Tras la hambruna enseñó a guardar semilla antes de repartir el grano y rechazó el trono.", "khanae", buttons);
        List<TitleLayout.Line> lines = DialogLines.forCard(view);
        assertEquals(DialogFont.LINES, lines.size());
        assertEquals("Khanae", lines.get(0).text());
        assertEquals(DialogLines.GOLD, lines.get(0).rgb());
        assertEquals("Constelación de la", lines.get(1).text());
        for (TitleLayout.Line l : lines) assertTrue(l.text().length() <= DialogFont.PANEL_CHARS, l.text());
        assertTrue(lines.get(lines.size() - 1).text().endsWith("…"), "el texto que no cabe termina en puntos suspensivos");
        for (int i = 0; i < lines.size(); i++) assertEquals(i, lines.get(i).slot());
    }

    @Test void noticeShowsTitleSpeakerAndMessage() {
        List<TitleLayout.Line> lines = DialogLines.forNotice("Regalo divino", "Khanae", "Quiero ayudarte. Acepta 150 AC, por favor.");
        assertEquals(-1, lines.get(0).slot());
        assertEquals("Regalo divino", lines.get(0).text());
        assertEquals("Khanae", lines.get(1).text());
        assertEquals(0, lines.get(1).slot());
        assertTrue(lines.size() >= 3);
        for (TitleLayout.Line l : lines.subList(2, lines.size())) assertEquals(DialogLines.WHITE, l.rgb());
    }
}
