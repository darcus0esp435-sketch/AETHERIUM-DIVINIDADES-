package com.aetherium.divinidades.manifest;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;

/**
 * Presenta manifestaciones y recompensas al jugador: título con icono (fuente del resource pack), copia en el chat y sonido.
 * Las duraciones se leen de config.yml (por defecto 5 segundos en total). Debe llamarse desde el hilo principal.
 */
public final class ManifestationDisplay {
    private static final Key ICON_FONT = Key.key("aetherium", "divinities");
    private static final Key DEFAULT_FONT = Key.key("minecraft", "default");

    private final JavaPlugin plugin;

    public ManifestationDisplay(JavaPlugin plugin) { this.plugin = plugin; }

    private Title.Times times() {
        FileConfiguration c = plugin.getConfig();
        int in = Math.max(0, c.getInt("manifest.title.fade-in-ticks", 5));
        int stay = Math.max(1, c.getInt("manifest.title.stay-ticks", 90));
        int out = Math.max(0, c.getInt("manifest.title.fade-out-ticks", 5));
        return Title.Times.times(Duration.ofMillis(in * 50L), Duration.ofMillis(stay * 50L), Duration.ofMillis(out * 50L));
    }

    /** Manifestación narrativa: el icono arriba, el mensaje justo debajo. */
    public void showManifestation(Player player, Icon icon, String text) {
        FileConfiguration c = plugin.getConfig();
        if (c.getBoolean("manifest.title.enabled", true)) {
            Component main = Component.text(String.valueOf(icon.glyph())).font(ICON_FONT);
            Component sub = Component.text(text, NamedTextColor.LIGHT_PURPLE).font(DEFAULT_FONT);
            player.showTitle(Title.title(main, sub, times()));
        }
        if (c.getBoolean("manifest.chat-copy", true)) player.sendMessage(Component.text(text, NamedTextColor.LIGHT_PURPLE));
        playSound(player, c.getString("manifest.sound", "minecraft:block.amethyst_block.chime"));
    }

    /** Recompensa: icono y cantidad destacados (por ejemplo «+100 AC») y la línea de patrocinio debajo. */
    public void showReward(Player player, Icon icon, String big, String subtitle) {
        FileConfiguration c = plugin.getConfig();
        if (c.getBoolean("manifest.title.enabled", true)) {
            Component main = Component.text(String.valueOf(icon.glyph())).font(ICON_FONT)
                    .append(Component.text(" " + big, NamedTextColor.GOLD).font(DEFAULT_FONT));
            Component sub = Component.text(subtitle, NamedTextColor.YELLOW).font(DEFAULT_FONT);
            player.showTitle(Title.title(main, sub, times()));
        }
        if (c.getBoolean("manifest.chat-copy", true)) player.sendMessage(Component.text(subtitle + " " + big, NamedTextColor.GOLD));
        playSound(player, c.getString("manifest.reward-sound", "minecraft:entity.player.levelup"));
    }

    private static void playSound(Player player, String key) {
        if (key == null || key.isBlank()) return;
        player.playSound(player.getLocation(), key, 0.8f, 1.2f);
    }
}
