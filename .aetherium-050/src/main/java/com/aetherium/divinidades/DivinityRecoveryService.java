package com.aetherium.divinidades;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class DivinityRecoveryService {
    public enum Status { ACTIVE, CAIDA_DIVINA, RECOVERING }

    public record Recovery(String id, Status status, long fallenAt, long completesAt,
                           long contributionMillis) {}

    private final JavaPlugin plugin;
    private final Map<String, Recovery> records = new HashMap<>();
    private final File file;

    public DivinityRecoveryService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "divinidades.yml");
    }

    public synchronized void load() {
        records.clear();
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("divinities");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            Status status;
            try { status = Status.valueOf(s.getString("status", "ACTIVE")); }
            catch (IllegalArgumentException ex) { status = Status.ACTIVE; }
            records.put(id, new Recovery(id, status, s.getLong("fallen-at"),
                    s.getLong("completes-at"), s.getLong("contribution-ms")));
        }
    }

    public synchronized void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Recovery r : records.values()) {
            String p = "divinities." + r.id();
            yaml.set(p + ".status", r.status().name());
            yaml.set(p + ".fallen-at", r.fallenAt());
            yaml.set(p + ".completes-at", r.completesAt());
            yaml.set(p + ".contribution-ms", r.contributionMillis());
        }
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("No se pudo guardar divinidades.yml: " + ex.getMessage());
        }
    }

    /** Una caída nunca crea un estado de muerte definitiva. */
    public synchronized Recovery beginFall(String id) {
        requireId(id);
        long now = System.currentTimeMillis();
        long hours = Math.max(1, plugin.getConfig().getLong("recovery.initial-hours", 72));
        Recovery r = new Recovery(id, Status.CAIDA_DIVINA, now,
                now + hours * 3_600_000L, 0L);
        records.put(id, r);
        save();
        return r;
    }

    /** Las ofrendas se validan y consumen en el módulo económico/inventario antes de invocar este método. */
    public synchronized Recovery contribute(String id, long reductionMillis) {
        Recovery old = records.get(id);
        if (old == null || old.status() == Status.ACTIVE) throw new IllegalStateException("La divinidad no está en Caída Divina.");
        if (reductionMillis <= 0) throw new IllegalArgumentException("La reducción debe ser positiva.");
        long minimum = Math.max(0, plugin.getConfig().getLong("recovery.minimum-hours", 6)) * 3_600_000L;
        long now = System.currentTimeMillis();
        long proposed = Math.max(now + minimum, old.completesAt() - reductionMillis);
        Recovery updated = new Recovery(id, Status.RECOVERING, old.fallenAt(), proposed,
                old.contributionMillis() + reductionMillis);
        records.put(id, updated);
        save();
        return updated;
    }

    public synchronized Optional<Recovery> get(String id) {
        Recovery r = records.get(id);
        if (r == null) return Optional.empty();
        if (r.status() != Status.ACTIVE && System.currentTimeMillis() >= r.completesAt()) {
            r = new Recovery(id, Status.ACTIVE, 0L, 0L, r.contributionMillis());
            records.put(id, r);
            save();
        }
        return Optional.of(r);
    }

    private static void requireId(String id) {
        if (id == null || !id.matches("[a-z0-9_.:-]{2,96}")) throw new IllegalArgumentException("ID de divinidad inválido.");
    }
}
