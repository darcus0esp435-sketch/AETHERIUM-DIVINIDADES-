package com.aetherium.divinidades;

import org.bukkit.plugin.java.JavaPlugin;

public final class AetheriumDivinidadesPlugin extends JavaPlugin {
    private DivinityRecoveryService recoveryService;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.recoveryService = new DivinityRecoveryService(this);
        recoveryService.load();
        getLogger().info("AETHERIUM-DIVINIDADES 0.1.0 habilitado. La protección de Aevian está activa.");
    }

    @Override
    public void onDisable() {
        if (recoveryService != null) recoveryService.save();
    }

    public DivinityRecoveryService recovery() {
        return recoveryService;
    }
}
