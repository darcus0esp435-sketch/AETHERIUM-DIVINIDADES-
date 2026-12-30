package com.aetherium.divinidades.admin;

import com.aetherium.divinidades.ai.AiEngine;
import com.aetherium.divinidades.awareness.DivineAwareness;
import com.aetherium.divinidades.bonds.FavorKind;
import com.aetherium.divinidades.bonds.Pact;
import com.aetherium.divinidades.core.DivineServices;
import com.aetherium.divinidades.emotions.EmotionalState;
import com.aetherium.divinidades.emotions.Mood;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.manifest.Icon;
import com.aetherium.divinidades.relationships.SocialFeeling;
import com.aetherium.divinidades.sponsorship.TransactionLedger;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Herramientas administrativas de la mente, las relaciones, la IA, los pactos y el patrocinio.
 * Ninguna de estas órdenes borra identidad ni memoria permanente.
 */
public final class AdminExtraCommands {
    private interface Task { void run() throws Exception; }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);

    private final JavaPlugin plugin;
    private final DivineIdentityRegistry identities;
    private final Supplier<DivineServices> services;
    private final Runnable reloadAi;

    public AdminExtraCommands(JavaPlugin plugin, DivineIdentityRegistry identities, Supplier<DivineServices> services, Runnable reloadAi) {
        this.plugin = plugin; this.identities = identities; this.services = services; this.reloadAi = reloadAi;
    }

    public boolean handle(CommandSender sender, String[] args) {
        if (args.length == 0) return false;
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "mind", "goals", "relations", "events", "autonomy", "ai", "task-reset", "perf", "manifest-test",
                 "pact", "favor-done", "sponsor", "favorability", "chat-status" -> { }
            default -> { return false; }
        }
        DivineServices s = services.get();
        if (s == null) { sender.sendMessage("§cEste sistema necesita la memoria persistente (memory.enabled) y no está disponible."); return true; }
        switch (sub) {
            case "mind" -> mind(sender, s, args);
            case "goals" -> goals(sender, s, args);
            case "relations" -> relations(sender, s, args);
            case "events" -> events(sender, s, args);
            case "autonomy" -> autonomy(sender, s, args);
            case "ai" -> ai(sender, s, args);
            case "task-reset" -> taskReset(sender, s, args);
            case "perf" -> perf(sender, s);
            case "manifest-test" -> manifestTest(sender, s, args);
            case "pact" -> pact(sender, s, args);
            case "favor-done" -> favorDone(sender, s, args);
            case "sponsor" -> sponsor(sender, s, args);
            case "favorability" -> favorability(sender, s, args);
            case "chat-status" -> chatStatus(sender, s);
            default -> { }
        }
        return true;
    }

    // ------------------------------------------------------------------ mente

    private void mind(CommandSender sender, DivineServices s, String[] args) {
        DivineProfile p = profile(sender, args, 1);
        if (p == null) return;
        async(sender, () -> {
            long now = System.currentTimeMillis();
            EmotionalState mood = s.emotions.get(p.id(), now);
            StringBuilder levels = new StringBuilder();
            for (Mood m : Mood.values()) if (mood.level(m) > 0) levels.append(m).append('=').append(mood.level(m)).append(' ');
            long rest = s.state.getLong(p.id(), "rest-until", 0);
            sender.sendMessage("§d" + p.displayName() + " §7(" + p.id() + ") · " + p.category());
            sender.sendMessage("§7Ánimo dominante: §f" + mood.dominant() + " §7" + levels.toString().trim());
            sender.sendMessage("§7Autonomía: §f" + (s.autonomy.isAutonomous(p.id()) ? "activa" : "desactivada")
                    + " §7· IA suspendida: §f" + (s.autonomy.isAiSuspended(p.id()) ? "sí" : "no")
                    + (rest > now ? " §7· Descansa hasta §f" + TIME.format(Instant.ofEpochMilli(rest)) : ""));
            sender.sendMessage("§7Presupuesto de patrocinio: §f" + s.budget.available(p, now) + " / " + p.wealthAc() + " AC");
            s.goals.seed(p, now);
            long active = s.goals.list(p.id()).stream().filter(g -> g.status().equals("ACTIVE")).count();
            sender.sendMessage("§7Objetivos activos: §f" + active + " §7· Recuerdos: §f" + s.store.countEpisodes(p.id()));
        });
    }

    private void goals(CommandSender sender, DivineServices s, String[] args) {
        DivineProfile p = profile(sender, args, 1);
        if (p == null) return;
        async(sender, () -> {
            s.goals.seed(p, System.currentTimeMillis());
            var list = s.goals.list(p.id());
            if (list.isEmpty()) sender.sendMessage("§7Sin objetivos registrados.");
            for (var g : list) sender.sendMessage("§8#" + g.id() + " §7[" + g.status() + (g.longTerm() ? ", largo plazo" : "") + "] §f" + g.text());
        });
    }

    private void relations(CommandSender sender, DivineServices s, String[] args) {
        DivineProfile p = profile(sender, args, 1);
        if (p == null) return;
        async(sender, () -> {
            boolean any = false;
            for (DivineProfile other : identities.all()) {
                if (other.id().equals(p.id())) continue;
                Map<SocialFeeling, Integer> v = s.graph.all(p.id(), other.id());
                StringBuilder sb = new StringBuilder();
                for (Map.Entry<SocialFeeling, Integer> e : v.entrySet()) if (e.getValue() != 0) sb.append(e.getKey()).append('=').append(e.getValue()).append(' ');
                if (sb.length() == 0) continue;
                sender.sendMessage("§d" + other.displayName() + " §7(afinidad " + com.aetherium.divinidades.relationships.SocialGraph.affinityOf(v) + "): §f" + sb.toString().trim());
                any = true;
            }
            if (!any) sender.sendMessage("§7Aún no tiene relaciones con otras divinidades.");
        });
    }

    private void events(CommandSender sender, DivineServices s, String[] args) {
        DivineProfile p = profile(sender, args, 1);
        if (p == null) return;
        int n = args.length > 2 ? parse(args[2], 10) : 10;
        async(sender, () -> {
            List<DivineAwareness.StoredObservation> list = s.awareness.recent(p.id(), Math.max(1, Math.min(30, n)));
            if (list.isEmpty()) sender.sendMessage("§7Sin acontecimientos observados.");
            for (var o : list) sender.sendMessage("§8" + TIME.format(Instant.ofEpochMilli(o.createdAt())) + " §7" + o.playerName() + " · " + o.type()
                    + " (" + o.significance() + ")" + (o.shared() ? " · comentado" : ""));
        });
    }

    private void autonomy(CommandSender sender, DivineServices s, String[] args) {
        if (args.length != 3) { sender.sendMessage("§eUso: /aediv autonomy <id> on|off"); return; }
        DivineProfile p = profile(sender, args, 1);
        if (p == null) return;
        boolean on = args[2].equalsIgnoreCase("on");
        async(sender, () -> {
            s.autonomy.setAutonomous(p.id(), on, System.currentTimeMillis());
            sender.sendMessage("§aAutonomía de §e" + p.displayName() + "§a: " + (on ? "activada" : "desactivada"));
        });
    }

    private void taskReset(CommandSender sender, DivineServices s, String[] args) {
        DivineProfile p = profile(sender, args, 1);
        if (p == null) return;
        async(sender, () -> {
            s.social.resetTasks(p.id(), System.currentTimeMillis());
            sender.sendMessage("§aSe reinició la actividad pendiente de §e" + p.displayName() + "§a. Su identidad y su memoria no se han tocado.");
        });
    }

    // ------------------------------------------------------------------ IA y rendimiento

    private void ai(CommandSender sender, DivineServices s, String[] args) {
        String usage = "§eUso: /aediv ai status | errors | limits | suspend [id] | resume [id] | model <nombre> | reload";
        if (args.length < 2) { sender.sendMessage(usage); return; }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "status", "errors" -> {
                AiEngine e = s.ai.engine();
                if (e == null) { sender.sendMessage("§7El motor de IA está desactivado (ai.enabled: false). Las divinidades usan sus decisiones locales."); return; }
                AiEngine.Stats st = e.stats();
                sender.sendMessage("§dMotor: §f" + st.provider() + " §7· " + (st.suspended() ? "§cSUSPENDIDO" : st.online() ? "§aen línea" : "§cfuera de línea (reintentando)"));
                sender.sendMessage("§7Solicitudes: §f" + st.submitted() + " §7· completadas: §f" + st.completed() + " §7· fallidas: §f" + st.failed()
                        + " §7· rechazadas: §f" + st.rejected() + " §7· caché: §f" + st.cacheHits() + " §7· en cola: §f" + st.queued());
                sender.sendMessage("§7Latencia media: §f" + Math.round(st.avgLatencyMillis()) + " ms" + (st.lastError().isEmpty() ? "" : " §7· último error: §c" + st.lastError()));
            }
            case "limits" -> sender.sendMessage("§7Límites en config.yml (ai.*): concurrencia " + plugin.getConfig().getInt("ai.max-concurrent", 1)
                    + ", cola " + plugin.getConfig().getInt("ai.queue-capacity", 32) + ", tiempo límite " + plugin.getConfig().getLong("ai.timeout-seconds", 30)
                    + " s, caché " + plugin.getConfig().getInt("ai.cache-entries", 128) + ". Cambia el archivo y usa /aediv ai reload.");
            case "suspend", "resume" -> {
                boolean suspend = args[1].equalsIgnoreCase("suspend");
                if (args.length == 2) {
                    AiEngine e = s.ai.engine();
                    if (e == null) { sender.sendMessage("§7No hay motor de IA activo."); return; }
                    e.setSuspended(suspend);
                    sender.sendMessage(suspend ? "§7IA suspendida para todas las divinidades (usan decisiones locales)." : "§aIA reanudada.");
                    return;
                }
                DivineProfile p = profile(sender, args, 2);
                if (p == null) return;
                async(sender, () -> {
                    s.autonomy.setAiSuspended(p.id(), suspend, System.currentTimeMillis());
                    sender.sendMessage("§aIA de §e" + p.displayName() + "§a: " + (suspend ? "suspendida" : "reanudada"));
                });
            }
            case "model" -> {
                if (args.length != 3) { sender.sendMessage("§eUso: /aediv ai model <nombre-del-modelo>"); return; }
                plugin.getConfig().set("ai.model", args[2]);
                plugin.saveConfig();
                reloadAi.run();
                sender.sendMessage("§aModelo configurado: §f" + args[2] + "§a. Las divinidades no pierden su memoria al cambiar de modelo.");
            }
            case "reload" -> { reloadAi.run(); sender.sendMessage("§aMotor de IA recargado desde config.yml."); }
            default -> sender.sendMessage(usage);
        }
    }

    private void perf(CommandSender sender, DivineServices s) {
        async(sender, () -> {
            Runtime rt = Runtime.getRuntime();
            sender.sendMessage("§dRendimiento §7· memoria JVM: §f" + (rt.totalMemory() - rt.freeMemory()) / 1_048_576 + " / " + rt.maxMemory() / 1_048_576 + " MB");
            sender.sendMessage("§7Recuerdos guardados: §f" + s.store.totalEpisodes() + " §7· conversaciones abiertas: §f" + s.chat.open().size()
                    + " §7· entregas recientes: §f" + s.ledger.recent(50).size());
            AiEngine e = s.ai.engine();
            if (e != null) {
                AiEngine.Stats st = e.stats();
                sender.sendMessage("§7IA: cola §f" + st.queued() + " §7· latencia §f" + Math.round(st.avgLatencyMillis()) + " ms §7· fallos §f" + st.failed());
            } else sender.sendMessage("§7IA desactivada: solo decisiones locales.");
        });
    }

    private void chatStatus(CommandSender sender, DivineServices s) {
        async(sender, () -> {
            var open = s.chat.open();
            sender.sendMessage("§dConversaciones divinas abiertas: §f" + open.size());
            for (var c : open) sender.sendMessage("§8" + c.channel() + " §7" + c.participants() + " · " + c.topic() + " (" + c.turns() + "/" + c.maxTurns() + ")" + (c.isPublic() ? "" : " §8[privada]"));
        });
    }

    // ------------------------------------------------------------------ manifestaciones

    private void manifestTest(CommandSender sender, DivineServices s, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Solo para jugadores."); return; }
        if (args.length != 2) { sender.sendMessage("§eUso: /aediv manifest-test <ICONO|reward>  (iconos: " + java.util.Arrays.toString(Icon.values()) + ")"); return; }
        if (args[1].equalsIgnoreCase("reward")) {
            s.display.showReward(player, Icon.AC_COINS, "+100 AC", "La constelación Z ha patrocinado tu aventura");
            return;
        }
        try {
            Icon icon = Icon.valueOf(args[1].toUpperCase(Locale.ROOT));
            s.manifest.test(player, icon, "«Una constelación te observa con considerable interés».");
        } catch (IllegalArgumentException ex) { sender.sendMessage("§cIcono desconocido."); }
    }

    // ------------------------------------------------------------------ pactos, favores y favorabilidad

    private void pact(CommandSender sender, DivineServices s, String[] args) {
        String usage = "§eUso: /aediv pact list <entidad> | info <id> | complete <id> | breach <id> | cancel <id> | expire";
        if (args.length < 2) { sender.sendMessage(usage); return; }
        async(sender, () -> {
            long now = System.currentTimeMillis();
            switch (args[1].toLowerCase(Locale.ROOT)) {
                case "list" -> {
                    if (args.length != 3) { sender.sendMessage(usage); return; }
                    var list = s.pacts.forGrantor(args[2].toLowerCase(Locale.ROOT), 20);
                    if (list.isEmpty()) sender.sendMessage("§7Sin pactos.");
                    for (Pact p : list) sender.sendMessage("§8" + p.id() + " §7" + p.status() + " → " + p.recipientId() + ": " + p.conditions());
                }
                case "info" -> {
                    if (args.length != 3) { sender.sendMessage(usage); return; }
                    Pact p = s.pacts.byId(args[2]).orElseThrow(() -> new IllegalArgumentException("No existe ese pacto."));
                    sender.sendMessage("§d" + p.id() + " §7" + p.status() + " · revisión " + p.revision());
                    for (String line : s.pacts.history(p.id())) sender.sendMessage("§8" + line);
                }
                case "complete" -> { if (args.length != 3) { sender.sendMessage(usage); return; } s.pacts.complete(args[2], now); sender.sendMessage("§aPacto marcado como cumplido."); }
                case "breach" -> { if (args.length != 3) { sender.sendMessage(usage); return; } s.pacts.breach(args[2], "registrado por un administrador", now); sender.sendMessage("§7Pacto marcado como incumplido."); }
                case "cancel" -> { if (args.length != 3) { sender.sendMessage(usage); return; } s.pacts.cancel(args[2], "cancelado por un administrador", now); sender.sendMessage("§7Pacto cancelado."); }
                case "expire" -> sender.sendMessage("§7Pactos expirados ahora: §f" + s.pacts.expireDue(now));
                default -> sender.sendMessage(usage);
            }
        });
    }

    private void favorDone(CommandSender sender, DivineServices s, String[] args) {
        if (args.length != 2) { sender.sendMessage("§eUso: /aediv favor-done <id-del-favor>"); return; }
        async(sender, () -> {
            s.favors.complete(args[1], System.currentTimeMillis());
            sender.sendMessage("§aFavor confirmado como cumplido. La divinidad lo recordará.");
        });
    }

    private void favorability(CommandSender sender, DivineServices s, String[] args) {
        if (args.length != 3) { sender.sendMessage("§eUso: /aediv favorability <entidad> <uuid-jugador>"); return; }
        DivineProfile p = profile(sender, args, 1);
        if (p == null) return;
        UUID player;
        try { player = UUID.fromString(args[2]); } catch (IllegalArgumentException ex) { sender.sendMessage("§cUUID inválido."); return; }
        async(sender, () -> {
            long now = System.currentTimeMillis();
            StringBuilder sb = new StringBuilder();
            for (FavorKind k : FavorKind.values()) {
                int c = s.favorability.count(p.id(), player, k);
                if (c > 0) sb.append(k).append('×').append(c).append(' ');
            }
            sender.sendMessage("§d" + p.displayName() + " §7→ favorabilidad: §f" + s.favorability.score(p, player, now)
                    + " §7· interés: §f" + s.awareness.interest().level(p, p.id(), player, now)
                    + (sb.length() > 0 ? " §7· hechos: §f" + sb.toString().trim() : ""));
        });
    }

    // ------------------------------------------------------------------ patrocinio

    private void sponsor(CommandSender sender, DivineServices s, String[] args) {
        String usage = "§eUso: /aediv sponsor status | recent | recover | claim <uuid>";
        if (args.length < 2) { sender.sendMessage(usage); return; }
        async(sender, () -> {
            long now = System.currentTimeMillis();
            switch (args[1].toLowerCase(Locale.ROOT)) {
                case "status" -> {
                    for (DivineProfile p : identities.all())
                        sender.sendMessage("§d" + p.displayName() + " §7presupuesto: §f" + s.budget.available(p, now) + " / " + p.wealthAc() + " AC");
                    if (identities.all().isEmpty()) sender.sendMessage("§7No hay divinidades registradas.");
                }
                case "recent" -> {
                    List<TransactionLedger.Tx> list = s.ledger.recent(10);
                    if (list.isEmpty()) sender.sendMessage("§7Sin transacciones.");
                    for (var tx : list) sender.sendMessage("§8" + TIME.format(Instant.ofEpochMilli(tx.createdAt())) + " §7" + tx.entityId() + " → " + tx.playerId()
                            + " · " + tx.kind() + " " + tx.displayName() + " · " + tx.status());
                }
                case "recover" -> sender.sendMessage("§7Entregas interrumpidas reencauzadas: §f" + s.ledger.recoverInterrupted());
                case "claim" -> {
                    if (args.length != 3) { sender.sendMessage(usage); return; }
                    s.sponsorship.claimAll(UUID.fromString(args[2]));
                    sender.sendMessage("§7Reintentando las entregas pendientes de ese jugador.");
                }
                default -> sender.sendMessage(usage);
            }
        });
    }

    // ------------------------------------------------------------------ utilidades

    private DivineProfile profile(CommandSender sender, String[] args, int index) {
        if (args.length <= index) { sender.sendMessage("§eIndica el id de la divinidad."); return null; }
        Optional<DivineProfile> found = identities.get(args[index].toLowerCase(Locale.ROOT));
        if (found.isEmpty()) sender.sendMessage("§cNo existe esa identidad (usa /aediv identity list).");
        return found.orElse(null);
    }

    private static int parse(String s, int fallback) {
        try { return Integer.parseInt(s); } catch (NumberFormatException ex) { return fallback; }
    }

    private void async(CommandSender sender, Task task) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try { task.run(); }
            catch (IllegalArgumentException | IllegalStateException ex) { sender.sendMessage("§c" + ex.getMessage()); }
            catch (Exception ex) {
                plugin.getLogger().warning("Error administrativo: " + ex.getMessage());
                sender.sendMessage("§cError: " + ex.getMessage());
            }
        });
    }
}
