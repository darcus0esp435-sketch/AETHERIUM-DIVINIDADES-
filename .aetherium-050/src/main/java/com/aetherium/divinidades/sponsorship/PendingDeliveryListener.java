package com.aetherium.divinidades.sponsorship;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Al entrar un jugador, reintenta sus regalos pendientes (estaba desconectado o tenía el inventario lleno). */
public final class PendingDeliveryListener implements Listener {
    private final JavaPlugin plugin;
    private final SponsorshipService service;

    public PendingDeliveryListener(JavaPlugin plugin, SponsorshipService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        var id = event.getPlayer().getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> service.claimAll(id), 100L);
    }
}
