package com.aetherium.divinidades.core.card;

import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ficha de una divinidad como inventario de 6 filas con el fondo dibujado por el resource pack (fuente aetherium:divinity_card).
 * Distribución: retrato (3x3 casillas) y panel de información (6x3) arriba; nueve botones de 3 casillas debajo. Los botones y el
 * panel son objetos invisibles con texto emergente; los botones no disponibles se oscurecen.
 */
public final class CardInventory implements Listener, CommandExecutor {
    static final CardAction[] LAYOUT = {CardAction.CONTRACT, CardAction.ACCEPT, CardAction.RENEW,
            CardAction.REJECT, CardAction.CANCEL, CardAction.SEAL, CardAction.STIGMA, null, CardAction.CLOSE};
    private static final long CANCEL_CONFIRM_MILLIS = 10_000L;

    static final class Holder implements InventoryHolder {
        final String entityId;
        final Map<Integer, CardAction> slots = new HashMap<>();
        Inventory inventory;
        Holder(String entityId) { this.entityId = entityId; }
        @Override public Inventory getInventory() { return inventory; }
    }

    private final JavaPlugin plugin;
    private final DivineCardService service;
    private final DivineIdentityRegistry identities;
    private final Map<String, Long> cancelArmed = new ConcurrentHashMap<>();

    public CardInventory(JavaPlugin plugin, DivineCardService service, DivineIdentityRegistry identities) {
        this.plugin = plugin; this.service = service; this.identities = identities;
    }

    /** Carácter del retrato de una divinidad en la fuente del pack. Debe coincidir con tools/make_card_assets.py. */
    public static char portraitGlyph(String portraitKey) { return (char) (0xE200 + Math.floorMod(portraitKey.hashCode(), 0x1000)); }

    static Component title(CardView view) {
        Character portrait = view.portraitKey().isEmpty() ? null : portraitGlyph(view.portraitKey());
        return TitleComponents.of(TitleLayout.build(TitleLayout.CARD_BACKGROUND, portrait, DialogLines.forCard(view)));
    }

    /** Posiciones (índice de casilla) de cada botón según LAYOUT: 3 filas x 3 columnas de botones, cada uno de 3 casillas. */
    static List<Integer> buttonSlots(int index) {
        int row = 3 + index / 3, col = (index % 3) * 3;
        List<Integer> out = new ArrayList<>();
        for (int c = 0; c < 3; c++) out.add(row * 9 + col + c);
        return out;
    }

    // ------------------------------------------------------------------ apertura

    public void open(Player player, String entityId) {
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                boolean admin = player.hasPermission("aetherium.divinidades.admin");
                if (!admin && !service.isKnown(uuid, entityId)) { player.sendMessage("§7Todavía no conoces a esa entidad."); return; }
                CardView view = service.view(uuid, entityId, System.currentTimeMillis());
                plugin.getServer().getScheduler().runTask(plugin, () -> render(player, view));
            } catch (SQLException | RuntimeException ex) {
                plugin.getLogger().warning("Ficha de divinidad: " + ex.getMessage());
                player.sendMessage("§cNo se pudo abrir la ficha.");
            }
        });
    }

    private void render(Player player, CardView view) {
        Holder holder = new Holder(view.entityId());
        Inventory inv = plugin.getServer().createInventory(holder, 54, title(view));
        holder.inventory = inv;

        List<Component> info = new ArrayList<>();
        info.add(line(view.heading(), NamedTextColor.LIGHT_PURPLE));
        if (!view.domainLine().isEmpty()) info.add(line(view.domainLine(), NamedTextColor.GRAY));
        info.add(line(" ", NamedTextColor.GRAY));
        for (String s : view.statusLines()) info.add(line(s, NamedTextColor.YELLOW));
        if (!view.lore().isEmpty()) {
            info.add(line(" ", NamedTextColor.GRAY));
            for (String s : DivineCardService.wrap(view.lore(), 40)) info.add(line(s, NamedTextColor.WHITE));
        }
        ItemStack panel = blank(false, line(view.heading(), NamedTextColor.LIGHT_PURPLE), info.subList(1, info.size()));
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) {
            inv.setItem(row * 9 + col, panel);
        }
        for (int i = 0; i < LAYOUT.length; i++) {
            CardAction action = LAYOUT[i];
            if (action == null) continue;
            CardView.Button button = view.buttons().get(action);
            boolean enabled = button != null && button.enabled();
            ItemStack item = blank(!enabled, line(action.label(), enabled ? NamedTextColor.GOLD : NamedTextColor.GRAY),
                    List.of(line(button == null ? "" : button.hint(), enabled ? NamedTextColor.WHITE : NamedTextColor.DARK_GRAY)));
            for (int slot : buttonSlots(i)) { inv.setItem(slot, item); holder.slots.put(slot, action); }
        }
        player.openInventory(inv);
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static ItemStack blank(boolean dim, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(Material.PAPER, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        meta.displayName(name);
        meta.lore(lore);
        NamespacedKey model = NamespacedKey.fromString(dim ? "aetherium:card_dim" : "aetherium:card_blank");
        if (model != null) meta.setItemModel(model);
        stack.setItemMeta(meta);
        return stack;
    }

    // ------------------------------------------------------------------ interacción

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        CardAction action = holder.slots.get(event.getRawSlot());
        if (action != null) handle(player, holder, action);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }

    private void handle(Player player, Holder holder, CardAction action) {
        if (action == CardAction.CLOSE) { player.closeInventory(); return; }
        UUID uuid = player.getUniqueId();
        String entity = holder.entityId;
        if (action == CardAction.CANCEL) {
            String key = uuid + ":" + entity;
            long now = System.currentTimeMillis();
            Long armed = cancelArmed.get(key);
            if (armed == null || now - armed > CANCEL_CONFIRM_MILLIS) {
                cancelArmed.put(key, now);
                player.sendMessage("§eVuelve a pulsar §6Cancelar§e en 10 segundos para terminar el pacto.");
                return;
            }
            cancelArmed.remove(key);
        }
        String name = player.getName();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                DivineCardService.ActionResult result = service.execute(uuid, name, entity, action, System.currentTimeMillis());
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    for (String m : result.messages()) player.sendMessage(m);
                    if (result.close()) player.closeInventory();
                });
                if (!result.close()) open(player, entity);
            } catch (IllegalArgumentException | IllegalStateException ex) {
                player.sendMessage("§c" + ex.getMessage());
            } catch (SQLException | RuntimeException ex) {
                plugin.getLogger().warning("Acción de ficha: " + ex.getMessage());
                player.sendMessage("§cOcurrió un error. Inténtalo de nuevo más tarde.");
            }
        });
    }

    // ------------------------------------------------------------------ comando /divinidad

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Este comando es solo para jugadores."); return true; }
        if (args.length == 1) { open(player, args[0].toLowerCase(Locale.ROOT)); return true; }
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                List<DivineProfile> known = service.knownBy(uuid);
                if (known.isEmpty()) { player.sendMessage("§7Aún no conoces a ninguna entidad divina."); return; }
                player.sendMessage("§dEntidades que conoces §7(usa /divinidad <id>):");
                for (DivineProfile p : known) player.sendMessage("§d" + p.displayName() + " §7· " + p.id());
            } catch (SQLException | RuntimeException ex) {
                player.sendMessage("§cNo se pudo consultar la lista.");
            }
        });
        return true;
    }

    /** Presenta una ficha al administrador sin comprobar el conocimiento (para pruebas). */
    public Optional<String> firstId() { return identities.all().stream().map(DivineProfile::id).findFirst(); }
}
