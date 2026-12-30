package com.aetherium.divinidades.notice;

import com.aetherium.divinidades.core.card.CardInventory;
import com.aetherium.divinidades.core.card.DialogFont;
import com.aetherium.divinidades.core.card.DialogLines;
import com.aetherium.divinidades.core.card.TitleComponents;
import com.aetherium.divinidades.core.card.TitleLayout;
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
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Ventana de aviso de una divinidad: cuadro con su retrato, cuadro con su mensaje y los botones Aceptar y Rechazar.
 * Se abre sola cuando llega un aviso (si el jugador no tiene otra ventana abierta) o con /divaviso.
 */
public final class NoticeInventory implements Listener, CommandExecutor {
    private static final int[] ACCEPT = {28, 29, 30};
    private static final int[] REJECT = {32, 33, 34};

    static final class Holder implements InventoryHolder {
        final String noticeId;
        Inventory inventory;
        Holder(String noticeId) { this.noticeId = noticeId; }
        @Override public Inventory getInventory() { return inventory; }
    }

    private final JavaPlugin plugin;
    private final NoticeService notices;
    private final DivineIdentityRegistry identities;

    public NoticeInventory(JavaPlugin plugin, NoticeService notices, DivineIdentityRegistry identities) {
        this.plugin = plugin; this.notices = notices; this.identities = identities;
    }

    private String speakerOf(Notice n) {
        if (n.title().equals(NoticeService.ANONYMOUS_TITLE)) return "Un mecenas desconocido";
        return identities.get(n.entityId()).map(DivineProfile::displayName).orElse("Una divinidad");
    }

    // ------------------------------------------------------------------ presentación

    /** Llamado cuando se crea un aviso (desde cualquier hilo). */
    public void present(Notice n) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Player player = plugin.getServer().getPlayer(n.playerId());
            if (player == null || !player.isOnline()) return;
            player.sendMessage("§d" + speakerOf(n) + "§7: §f" + n.message());
            if (plugin.getConfig().getBoolean("notices.auto-open", true) && player.getOpenInventory().getType() == InventoryType.CRAFTING) render(player, n);
            else player.sendMessage("§7Tienes un aviso pendiente: usa §e/divaviso§7 para responder.");
        });
    }

    private void render(Player player, Notice n) {
        Holder holder = new Holder(n.id());
        boolean anonymous = n.title().equals(NoticeService.ANONYMOUS_TITLE);
        Character portrait = null;
        if (!anonymous) {
            String key = identities.card(n.entityId()).portrait();
            if (!key.isEmpty()) portrait = CardInventory.portraitGlyph(key);
        }
        List<TitleLayout.Line> lines = DialogLines.forNotice(n.title(), speakerOf(n), n.message());
        Component title = TitleComponents.of(TitleLayout.build(TitleLayout.NOTICE_BACKGROUND, portrait, lines));
        Inventory inv = plugin.getServer().createInventory(holder, 36, title);
        holder.inventory = inv;

        List<Component> text = new ArrayList<>();
        for (String s : DialogFont.wrap(n.message(), 40)) text.add(line(s, NamedTextColor.WHITE));
        ItemStack panel = blank(false, line(speakerOf(n), NamedTextColor.LIGHT_PURPLE), text);
        for (int slot = 0; slot < 27; slot++) inv.setItem(slot, panel);
        ItemStack accept = blank(false, line("Aceptar", NamedTextColor.GOLD), List.of(line("Responder que sí", NamedTextColor.WHITE)));
        ItemStack reject = blank(false, line("Rechazar", NamedTextColor.GOLD), List.of(line("Responder que no (sin consecuencias)", NamedTextColor.WHITE)));
        for (int s : ACCEPT) inv.setItem(s, accept);
        for (int s : REJECT) inv.setItem(s, reject);
        player.openInventory(inv);
    }

    private static Component line(String text, NamedTextColor color) { return Component.text(text, color).decoration(TextDecoration.ITALIC, false); }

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

    // ------------------------------------------------------------------ respuesta

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        Boolean accept = contains(ACCEPT, slot) ? Boolean.TRUE : contains(REJECT, slot) ? Boolean.FALSE : null;
        if (accept != null) answer(player, holder.noticeId, accept);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }

    private static boolean contains(int[] slots, int slot) {
        for (int s : slots) if (s == slot) return true;
        return false;
    }

    private void answer(Player player, String noticeId, boolean accept) {
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                NoticeService.Result result = notices.resolve(noticeId, uuid, accept, System.currentTimeMillis());
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    player.closeInventory();
                    for (String m : result.messages()) player.sendMessage(m);
                });
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> openNext(player), 40L); // si hay más avisos esperando
            } catch (IllegalArgumentException | IllegalStateException ex) {
                player.sendMessage("§c" + ex.getMessage());
            } catch (SQLException | RuntimeException ex) {
                plugin.getLogger().warning("Respuesta a un aviso: " + ex.getMessage());
                player.sendMessage("§cOcurrió un error. Inténtalo de nuevo más tarde.");
            }
        });
    }

    /** Abre el aviso pendiente más antiguo del jugador, si lo hay. */
    public void openNext(Player player) {
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                List<Notice> pending = notices.pending(uuid, System.currentTimeMillis());
                if (pending.isEmpty()) return;
                Notice first = pending.get(0);
                plugin.getServer().getScheduler().runTask(plugin, () -> { if (player.isOnline()) render(player, first); });
            } catch (SQLException | RuntimeException ex) {
                plugin.getLogger().warning("Avisos pendientes: " + ex.getMessage());
            }
        });
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Este comando es solo para jugadores."); return true; }
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (notices.pending(uuid, System.currentTimeMillis()).isEmpty()) { player.sendMessage("§7No tienes avisos pendientes."); return; }
                openNext(player);
            } catch (SQLException | RuntimeException ex) { player.sendMessage("§cNo se pudo consultar tus avisos."); }
        });
        return true;
    }

    /** Al entrar, recuerda al jugador los avisos que le esperaban. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                int count = notices.pending(uuid, System.currentTimeMillis()).size();
                if (count > 0) player.sendMessage("§dTienes " + count + " aviso(s) de entidades divinas. Usa §e/divaviso§d para responder.");
            } catch (SQLException | RuntimeException ex) { /* sin avisos que mostrar */ }
        }), 120L);
    }
}
