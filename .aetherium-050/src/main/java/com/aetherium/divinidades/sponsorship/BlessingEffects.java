package com.aetherium.divinidades.sponsorship;

import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Aplica el efecto de una bendición. Siempre es un efecto temporal, leve y beneficioso: no hay penalizaciones destructivas. */
final class BlessingEffects {
    private BlessingEffects() {}

    static boolean apply(Player player, String kind, int seconds) {
        PotionEffectType type = switch (kind) {
            case "PROTECTION" -> PotionEffectType.RESISTANCE;
            case "FORTUNE" -> PotionEffectType.LUCK;
            case "STRENGTH" -> PotionEffectType.STRENGTH;
            case "SWIFTNESS" -> PotionEffectType.SPEED;
            case "REGENERATION" -> PotionEffectType.REGENERATION;
            default -> null;
        };
        if (type == null) return false;
        int ticks = Math.max(20, Math.min(600, seconds)) * 20;
        player.addPotionEffect(new PotionEffect(type, ticks, 0, true, true, true));
        return true;
    }
}
