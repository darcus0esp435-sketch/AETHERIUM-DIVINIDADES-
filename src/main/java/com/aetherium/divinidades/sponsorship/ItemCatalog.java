package com.aetherium.divinidades.sponsorship;

import com.aetherium.divinidades.manifest.Icon;

import java.util.List;
import java.util.Optional;

/** Objetos que una divinidad puede enviar, con su valor en AC. Lista cerrada: la IA nunca inventa objetos. */
public final class ItemCatalog {
    public record Entry(String key, String displayName, int valueAc, int amount, Icon icon) {}

    private ItemCatalog() {}

    public static final List<Entry> ALL = List.of(
            new Entry("BREAD", "Pan", 10, 6, Icon.CONSUMABLE),
            new Entry("COOKED_BEEF", "Filete cocinado", 15, 8, Icon.CONSUMABLE),
            new Entry("GOLDEN_CARROT", "Zanahoria dorada", 25, 6, Icon.CONSUMABLE),
            new Entry("IRON_INGOT", "Lingote de hierro", 20, 6, Icon.GIFT),
            new Entry("GOLD_INGOT", "Lingote de oro", 40, 4, Icon.GIFT),
            new Entry("POTION_HEALING", "Poción de curación", 60, 1, Icon.CONSUMABLE),
            new Entry("EMERALD", "Esmeralda", 60, 4, Icon.GIFT),
            new Entry("EXPERIENCE_BOTTLE", "Frasco de experiencia", 70, 8, Icon.GIFT),
            new Entry("ENDER_PEARL", "Perla de Ender", 80, 4, Icon.GIFT),
            new Entry("ARROW", "Flechas", 30, 16, Icon.WEAPON),
            new Entry("BOW", "Arco", 100, 1, Icon.WEAPON),
            new Entry("IRON_SWORD", "Espada de hierro", 120, 1, Icon.WEAPON),
            new Entry("GOLDEN_APPLE", "Manzana dorada", 150, 1, Icon.CONSUMABLE),
            new Entry("IRON_CHESTPLATE", "Peto de hierro", 200, 1, Icon.WEAPON),
            new Entry("DIAMOND", "Diamante", 200, 2, Icon.GIFT),
            new Entry("SEAL", "Sello divino", 0, 1, Icon.GIFT));

    public static Optional<Entry> find(String key) {
        for (Entry e : ALL) if (e.key().equals(key)) return Optional.of(e);
        return Optional.empty();
    }
}
