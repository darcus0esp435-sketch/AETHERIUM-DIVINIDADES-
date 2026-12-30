package com.aetherium.divinidades.admin;

import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Subcomandos administrativos de identidad y memoria. Las consultas a la base de datos se ejecutan
 * fuera del hilo principal. No hay ningún subcomando que borre memoria: la restauración exige
 * confirmación explícita y guarda antes una copia del estado actual.
 */
public final class DivineAdministration {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private final JavaPlugin plugin;
    private final DivineIdentityRegistry identities;
    private final Supplier<DivineMemoryStore> memory;

    public DivineAdministration(JavaPlugin plugin, DivineIdentityRegistry identities, Supplier<DivineMemoryStore> memory) {
        this.plugin = plugin;
        this.identities = identities;
        this.memory = memory;
    }

    /** Devuelve true si el subcomando es de este módulo. */
    public boolean handle(CommandSender sender, String[] args) {
        if (args.length == 0) return false;
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "identity": identity(sender, args); return true;
            case "memory": memoryRecent(sender, args); return true;
            case "memory-summary": memorySummary(sender, args); return true;
            case "memory-status": memoryStatus(sender); return true;
            case "memory-backup": memoryBackup(sender); return true;
            case "memory-restore": memoryRestore(sender, args); return true;
            default: return false;
        }
    }

    private void identity(CommandSender sender, String[] args) {
        if (args.length == 2 && args[1].equalsIgnoreCase("list")) {
            List<DivineProfile> all = identities.all();
            if (all.isEmpty()) { sender.sendMessage("§7No hay identidades registradas en identities.yml."); return; }
            for (DivineProfile p : all) sender.sendMessage("§d" + p.id() + " §7· " + p.displayName() + " · " + p.category());
            return;
        }
        if (args.length == 2 && args[1].equalsIgnoreCase("reload")) {
            int count = identities.load(new File(plugin.getDataFolder(), "identities.yml"), plugin.getLogger());
            sender.sendMessage("§aIdentidades recargadas desde identities.yml: §f" + count + "§a. La memoria de cada divinidad no se ha tocado.");
            return;
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("show")) {
            Optional<DivineProfile> found = identities.get(args[2].toLowerCase(Locale.ROOT));
            if (found.isEmpty()) { sender.sendMessage("§7No existe esa identidad."); return; }
            DivineProfile p = found.get();
            sender.sendMessage("§d" + p.displayName() + " §7(" + p.id() + ") · " + p.category() + " · dominio: " + p.domain());
            StringBuilder traits = new StringBuilder();
            for (Trait t : Trait.values()) traits.append(t).append('=').append(p.trait(t)).append(' ');
            sender.sendMessage("§7Rasgos: §f" + traits.toString().trim());
            sender.sendMessage("§7Intereses: §f" + p.interests() + " §7· Disgustos: §f" + p.dislikes());
            sender.sendMessage("§7Temores: §f" + p.fears() + " §7· Objetivos: §f" + p.goals());
            sender.sendMessage("§7Riqueza: §f" + p.wealthAc() + " AC");
            return;
        }
        sender.sendMessage("§eUso: /aediv identity list | show <id> | reload");
    }

    private void memoryRecent(CommandSender sender, String[] args) {
        DivineMemoryStore store = requireStore(sender);
        if (store == null) return;
        if (args.length < 2 || args.length > 3 || !DivineProfile.ID.matcher(args[1]).matches()) {
            sender.sendMessage("§eUso: /aediv memory <entidad> [cantidad]");
            return;
        }
        int n = 10;
        if (args.length == 3) {
            try { n = Math.max(1, Math.min(50, Integer.parseInt(args[2]))); }
            catch (NumberFormatException ex) { sender.sendMessage("§cCantidad inválida."); return; }
        }
        final int limit = n;
        final String entity = args[1];
        async(sender, () -> {
            List<DivineMemoryStore.Episode> episodes = store.recent(entity, limit);
            sender.sendMessage("§dRecuerdos recientes de §e" + entity + "§d (" + store.countEpisodes(entity) + " en total)");
            if (episodes.isEmpty()) sender.sendMessage("§7Sin recuerdos recientes.");
            for (DivineMemoryStore.Episode e : episodes)
                sender.sendMessage("§8" + TIME.format(Instant.ofEpochMilli(e.createdAt())) + " §7[" + e.importance() + "] §f" + e.summary());
        });
    }

    private void memorySummary(CommandSender sender, String[] args) {
        DivineMemoryStore store = requireStore(sender);
        if (store == null) return;
        if (args.length != 2 || !DivineProfile.ID.matcher(args[1]).matches()) {
            sender.sendMessage("§eUso: /aediv memory-summary <entidad>");
            return;
        }
        final String entity = args[1];
        async(sender, () -> {
            List<DivineMemoryStore.Summary> list = store.summaries(entity, 5);
            if (list.isEmpty()) sender.sendMessage("§7Aún no hay recuerdos consolidados para esa entidad.");
            for (DivineMemoryStore.Summary s : list)
                sender.sendMessage("§8" + TIME.format(Instant.ofEpochMilli(s.createdAt())) + " §f" + s.text());
        });
    }

    private void memoryStatus(CommandSender sender) {
        DivineMemoryStore store = requireStore(sender);
        if (store == null) return;
        async(sender, () -> sender.sendMessage("§dMemoria persistente activa. Recuerdos totales: §f" + store.totalEpisodes()
                + " §7· Entidades con memoria: §f" + store.entityIds().size()));
    }

    private void memoryBackup(CommandSender sender) {
        DivineMemoryStore store = requireStore(sender);
        if (store == null) return;
        async(sender, () -> {
            File target = new File(backupDir(), "divine-memory-" + STAMP.format(Instant.now()) + ".db");
            store.backupTo(target);
            sender.sendMessage("§aRespaldo creado: §f" + target.getName());
        });
    }

    private void memoryRestore(CommandSender sender, String[] args) {
        DivineMemoryStore store = requireStore(sender);
        if (store == null) return;
        if (args.length != 3 || !args[2].equals("CONFIRMAR")) {
            sender.sendMessage("§eUso: /aediv memory-restore <archivo-de-backups> CONFIRMAR");
            sender.sendMessage("§7Antes de restaurar se guarda una copia del estado actual.");
            return;
        }
        String name = args[1];
        if (name.contains("/") || name.contains("\\") || name.contains("..")) {
            sender.sendMessage("§cEl archivo debe estar dentro de la carpeta de respaldos.");
            return;
        }
        final File backup = new File(backupDir(), name);
        async(sender, () -> {
            File pre = new File(backupDir(), "pre-restore-" + STAMP.format(Instant.now()) + ".db");
            store.restoreFrom(backup, pre);
            sender.sendMessage("§aMemoria restaurada desde §f" + name + "§a. Copia previa: §f" + pre.getName());
        });
    }

    private File backupDir() {
        String dir = plugin.getConfig().getString("memory.backup-directory", "backups");
        if (dir.contains("..") || dir.startsWith("/") || dir.contains(":")) dir = "backups";
        return new File(plugin.getDataFolder(), dir);
    }

    private DivineMemoryStore requireStore(CommandSender sender) {
        DivineMemoryStore store = memory.get();
        if (store == null) sender.sendMessage("§cLa memoria persistente no está disponible (revisa memory.enabled y la consola).");
        return store;
    }

    private interface Task { void run() throws Exception; }

    private void async(CommandSender sender, Task task) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try { task.run(); }
            catch (Exception ex) {
                plugin.getLogger().warning("Error administrativo de memoria: " + ex.getMessage());
                sender.sendMessage("§cError: " + ex.getMessage());
            }
        });
    }
}
