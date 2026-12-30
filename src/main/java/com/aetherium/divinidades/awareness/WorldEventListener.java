package com.aetherium.divinidades.awareness;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Traduce solo acontecimientos relevantes del servidor en observaciones. No reacciona a romper bloques ni a matar criaturas comunes.
 * Otros módulos (Grietas, pactos, ofrendas) pueden llamar directamente a DivineAwareness.observe.
 */
public final class WorldEventListener implements Listener {
    private static final long WINDOW = 30 * 60_000L;

    private final JavaPlugin plugin;
    private final DivineAwareness awareness;
    private final Map<UUID, List<Long>> deaths = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastAdvancement = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastWorldChange = new ConcurrentHashMap<>();

    public WorldEventListener(JavaPlugin plugin, DivineAwareness awareness) {
        this.plugin = plugin;
        this.awareness = awareness;
    }

    private void send(Observation observation) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> awareness.observe(observation));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        long now = System.currentTimeMillis();
        List<Long> list = deaths.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>());
        int recent;
        synchronized (list) {
            list.removeIf(t -> now - t > WINDOW);
            list.add(now);
            recent = list.size();
        }
        if (recent >= 3) send(new Observation(p.getUniqueId(), p.getName(), ObservationType.REPEATED_DEFEAT, recent + " derrotas seguidas", Math.min(9, 3 + recent), now));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    @SuppressWarnings("deprecation")
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead instanceof Player) return;
        Player killer = dead.getKiller();
        if (killer == null || dead.getMaxHealth() < 100) return;
        String name = dead.getCustomName() != null ? dead.getCustomName() : dead.getType().name();
        send(new Observation(killer.getUniqueId(), killer.getName(), ObservationType.BOSS_DEFEATED, name, 8, System.currentTimeMillis()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        String key = event.getAdvancement().getKey().getKey();
        if (key.startsWith("recipes/") || key.endsWith("/root")) return;
        Player p = event.getPlayer();
        long now = System.currentTimeMillis();
        Long last = lastAdvancement.put(p.getUniqueId(), now);
        if (last != null && now - last < 10 * 60_000L) return;
        send(new Observation(p.getUniqueId(), p.getName(), ObservationType.FEAT, key, 6, now));
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player p = event.getPlayer();
        long now = System.currentTimeMillis();
        Long last = lastWorldChange.put(p.getUniqueId(), now);
        if (last != null && now - last < 30 * 60_000L) return;
        send(new Observation(p.getUniqueId(), p.getName(), ObservationType.EXPLORED_WORLD, p.getWorld().getName(), 4, now));
    }
}
