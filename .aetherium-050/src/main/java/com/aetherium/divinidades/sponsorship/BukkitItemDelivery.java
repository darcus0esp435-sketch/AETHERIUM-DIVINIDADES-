package com.aetherium.divinidades.sponsorship;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.util.List;

/** Entrega segura de objetos: solo del catálogo cerrado y solo si caben enteros en el inventario (sin entregas parciales). */
final class BukkitItemDelivery {
    enum Result { DELIVERED, INVENTORY_FULL, REJECTED }

    private BukkitItemDelivery() {}

    static Result give(Player player, String key, int amount, String loreLine, String displayName) {
        if (ItemCatalog.find(key).isEmpty() || amount < 1) return Result.REJECTED;
        ItemStack stack = build(key, amount, loreLine, displayName);
        if (stack == null) return Result.REJECTED;
        if (!hasRoom(player, stack)) return Result.INVENTORY_FULL;
        player.getInventory().addItem(stack);
        return Result.DELIVERED;
    }

    private static ItemStack build(String key, int amount, String loreLine, String displayName) {
        ItemStack stack;
        if (key.equals("SEAL")) {
            stack = new ItemStack(Material.PAPER, 1);
            ItemMeta seal = stack.getItemMeta();
            if (seal != null && displayName != null) { seal.displayName(Component.text(displayName, NamedTextColor.LIGHT_PURPLE)); stack.setItemMeta(seal); }
        } else if (key.equals("POTION_HEALING")) {
            stack = new ItemStack(Material.POTION, amount);
            if (stack.getItemMeta() instanceof PotionMeta meta) {
                meta.setBasePotionType(PotionType.HEALING);
                stack.setItemMeta(meta);
            }
        } else {
            Material material = Material.matchMaterial(key);
            if (material == null || !material.isItem()) return null;
            stack = new ItemStack(material, amount);
        }
        if (loreLine != null && !loreLine.isBlank()) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.lore(List.of(Component.text(loreLine, NamedTextColor.GRAY)));
                stack.setItemMeta(meta);
            }
        }
        return stack;
    }

    private static boolean hasRoom(Player player, ItemStack stack) {
        int needed = stack.getAmount();
        int max = stack.getMaxStackSize();
        for (ItemStack slot : player.getInventory().getStorageContents()) {
            if (slot == null || slot.getType().isAir()) needed -= max;
            else if (slot.isSimilar(stack)) needed -= Math.max(0, max - slot.getAmount());
            if (needed <= 0) return true;
        }
        return false;
    }
}
