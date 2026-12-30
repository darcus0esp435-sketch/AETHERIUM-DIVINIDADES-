package com.aetherium.divinidades.core.card;

import java.util.ArrayList;
import java.util.List;

/** Qué texto va en cada cuadro de la ficha y de los avisos. */
public final class DialogLines {
    public static final int GOLD = 0xD8B25A, LAVENDER = 0xC9B8FF, MUTED = 0xA899D6, WHITE = 0xFFFFFF, STATUS = 0xE8D27A, LORE = 0xCFC6E8;

    private DialogLines() {}

    /** Panel de información de la ficha: nombre, categoría, dominio, estado y un extracto de su historia. */
    public static List<TitleLayout.Line> forCard(CardView view) {
        List<String[]> rows = new ArrayList<>(); // {texto, color}
        rows.add(new String[]{DialogFont.fit(view.name(), DialogFont.PANEL_CHARS), Integer.toString(GOLD)});
        String sub = view.heading().startsWith(view.name() + ", ") ? view.heading().substring(view.name().length() + 2) : view.heading();
        for (String s : DialogFont.limit(DialogFont.wrap(sub, DialogFont.PANEL_CHARS), 2)) rows.add(new String[]{s, Integer.toString(LAVENDER)});
        if (!view.domainLine().isEmpty()) rows.add(new String[]{DialogFont.fit(view.domainLine(), DialogFont.PANEL_CHARS), Integer.toString(MUTED)});
        for (String s : view.statusLines()) for (String part : DialogFont.limit(DialogFont.wrap(s, DialogFont.PANEL_CHARS), 2)) rows.add(new String[]{part, Integer.toString(STATUS)});
        if (!view.lore().isEmpty()) for (String s : DialogFont.wrap(view.lore(), DialogFont.PANEL_CHARS)) rows.add(new String[]{s, Integer.toString(LORE)});
        List<TitleLayout.Line> out = new ArrayList<>();
        for (int i = 0; i < Math.min(DialogFont.LINES, rows.size()); i++) {
            String text = rows.get(i)[0];
            if (i == DialogFont.LINES - 1 && rows.size() > DialogFont.LINES) text = DialogFont.fit(text + "…", DialogFont.PANEL_CHARS);
            out.add(new TitleLayout.Line(DialogFont.PANEL_X, i, text, Integer.parseInt(rows.get(i)[1])));
        }
        return out;
    }

    /** Aviso: título en la franja superior, nombre de quien habla y su mensaje en el cuadro de diálogo. */
    public static List<TitleLayout.Line> forNotice(String title, String speaker, String message) {
        List<TitleLayout.Line> out = new ArrayList<>();
        out.add(new TitleLayout.Line(DialogFont.TITLE_X, -1, DialogFont.fit(title, DialogFont.TITLE_CHARS), GOLD));
        out.add(new TitleLayout.Line(DialogFont.PANEL_X, 0, DialogFont.fit(speaker, DialogFont.PANEL_CHARS), GOLD));
        List<String> body = DialogFont.limit(DialogFont.wrap(message, DialogFont.PANEL_CHARS), DialogFont.LINES - 1);
        for (int i = 0; i < body.size(); i++) out.add(new TitleLayout.Line(DialogFont.PANEL_X, i + 1, body.get(i), WHITE));
        return out;
    }
}
