package com.aetherium.divinidades.core.card;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

import java.util.List;

/** Convierte la composición del título en un componente de texto con las fuentes del resource pack. */
public final class TitleComponents {
    private TitleComponents() {}

    public static Component of(List<TitleLayout.Segment> segments) {
        Component root = null;
        for (TitleLayout.Segment s : segments) {
            Component part = Component.text(s.text(), TextColor.color(s.rgb())).font(Key.key("aetherium", s.font()));
            root = root == null ? part : root.append(part);
        }
        return root == null ? Component.text("") : root;
    }
}
