package com.aetherium.divinidades;

import com.aetherium.divinidades.admin.AdminExtraCommands;
import com.aetherium.divinidades.admin.DivineAdministration;
import com.aetherium.divinidades.ai.AiEngine;
import com.aetherium.divinidades.ai.AiHolder;
import com.aetherium.divinidades.ai.InferenceProvider;
import com.aetherium.divinidades.ai.LlamaCppProvider;
import com.aetherium.divinidades.ai.OllamaProvider;
import com.aetherium.divinidades.awareness.DivineAwareness;
import com.aetherium.divinidades.awareness.InterestTracker;
import com.aetherium.divinidades.awareness.Observation;
import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.awareness.WorldEventListener;
import com.aetherium.divinidades.bonds.FavorService;
import com.aetherium.divinidades.bonds.FavorProposer;
import com.aetherium.divinidades.bonds.FavorabilityService;
import com.aetherium.divinidades.bonds.OfferingService;
import com.aetherium.divinidades.bonds.PactProposer;
import com.aetherium.divinidades.bonds.PactService;
import com.aetherium.divinidades.brain.DecisionEngine;
import com.aetherium.divinidades.brain.GoalService;
import com.aetherium.divinidades.core.DivineServices;
import com.aetherium.divinidades.core.PlayerCommands;
import com.aetherium.divinidades.core.PrivateChatService;
import com.aetherium.divinidades.core.card.CardInventory;
import com.aetherium.divinidades.core.card.DivineCardService;
import com.aetherium.divinidades.notice.NoticeInventory;
import com.aetherium.divinidades.notice.NoticeService;
import com.aetherium.divinidades.emotions.EmotionService;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.manifest.Icon;
import com.aetherium.divinidades.manifest.ManifestationDisplay;
import com.aetherium.divinidades.manifest.ManifestationService;
import com.aetherium.divinidades.manifest.NotificationGate;
import com.aetherium.divinidades.manifest.PlayerNotifications;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.memory.RelationshipMemoryBridge;
import com.aetherium.divinidades.protection.ProtectionGuard;
import com.aetherium.divinidades.relationships.SocialGraph;
import com.aetherium.divinidades.social.ChatStore;
import com.aetherium.divinidades.social.SocialEngine;
import com.aetherium.divinidades.sponsorship.BudgetService;
import com.aetherium.divinidades.sponsorship.PendingDeliveryListener;
import com.aetherium.divinidades.sponsorship.SponsorshipService;
import com.aetherium.divinidades.sponsorship.TransactionLedger;
import com.aetherium.divinidades.state.AutonomyControl;
import com.aetherium.divinidades.state.DivineStateStore;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.SQLException;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

public final class AetheriumDivinidadesPlugin extends JavaPlugin {
    private DivinityRecoveryService recoveryService;
    private DivinityConversationService conversations;
    private DivinityRelationshipService relationships;
    private DivinityPlayerEventBridge eventBridge;
    private DivinityWorldEventBridge worldEventBridge;
    private ProtectionGuard protection;
    private DivineIdentityRegistry identities;
    private volatile DivineMemoryStore memoryStore;
    private volatile DivineServices services;
    private ExecutorService memoryExecutor;
    private DivineAdministration administration;
    private AdminExtraCommands adminExtra;
    private AiHolder aiHolder;
    private CardInventory cardUi;
    private NoticeInventory noticeUi;
    private final Random random = new Random();

    @Override public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "identities.yml").exists()) saveResource("identities.yml", false);
        protection = new ProtectionGuard();
        identities = new DivineIdentityRegistry();
        int identityCount = identities.load(new File(getDataFolder(), "identities.yml"), getLogger());
        recoveryService = new DivinityRecoveryService(this); recoveryService.load();
        relationships = new DivinityRelationshipService(this); relationships.load();
        conversations = new DivinityConversationService(this, relationships); conversations.load();
        eventBridge = new DivinityPlayerEventBridge(relationships);
        worldEventBridge = new DivinityWorldEventBridge(eventBridge);
        aiHolder = new AiHolder(null);
        openMemory();
        administration = new DivineAdministration(this, identities, () -> memoryStore);
        adminExtra = new AdminExtraCommands(this, identities, () -> services, this::reloadAi);
        var manager = getServer().getServicesManager();
        manager.register(DivinityPlayerEventBridge.class, eventBridge, this, ServicePriority.Normal);
        manager.register(DivinityWorldEventBridge.class, worldEventBridge, this, ServicePriority.Normal);
        manager.register(ProtectionGuard.class, protection, this, ServicePriority.Normal);
        manager.register(DivineIdentityRegistry.class, identities, this, ServicePriority.Normal);
        getCommand("aediv").setExecutor(this::onDivinityCommand);
        registerPlayerCommands();
        getLogger().info("AETHERIUM-DIVINIDADES 0.3.7 habilitado. La protección de Aevian está activa. Identidades: " + identityCount
                + ". Memoria persistente: " + (memoryStore != null ? "activa" : "desactivada")
                + ". Vida autónoma: " + (services != null ? "activa" : "desactivada")
                + ". Motor de IA: " + (aiHolder.engine() != null ? aiHolder.engine().stats().provider() : "desactivado (decisiones locales)") + ".");
    }

    @Override public void onDisable() {
        getServer().getScheduler().cancelTasks(this);
        getServer().getServicesManager().unregisterAll(this);
        if (relationships != null) relationships.setMemorySink(null);
        if (aiHolder != null) aiHolder.close();
        if (memoryExecutor != null) {
            memoryExecutor.shutdown();
            try { memoryExecutor.awaitTermination(5, TimeUnit.SECONDS); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
        }
        DivineMemoryStore store = memoryStore;
        memoryStore = null;
        services = null;
        if (store != null) {
            try { store.close(); } catch (SQLException ex) { getLogger().warning("No se pudo cerrar la memoria: " + ex.getMessage()); }
        }
        if (recoveryService != null) recoveryService.save();
        if (relationships != null) relationships.save();
    }

    // ------------------------------------------------------------------ memoria y servicios

    /** La memoria persistente es opcional: si falla, el plugin sigue funcionando con los YAML existentes. */
    private void openMemory() {
        if (!getConfig().getBoolean("memory.enabled", true)) return;
        try {
            File db = new File(getDataFolder(), getConfig().getString("memory.database-file", "divine-memory.db"));
            DivineMemoryStore store = DivineMemoryStore.open(db);
            memoryStore = store;
            memoryExecutor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "aetherium-memory");
                t.setDaemon(true);
                return t;
            });
            relationships.setMemorySink(event -> memoryExecutor.execute(() -> {
                try { RelationshipMemoryBridge.store(store, event); }
                catch (SQLException | RuntimeException ex) { getLogger().warning("Recuerdo no guardado: " + ex.getMessage()); }
            }));
            var legacy = relationships.allMemories();
            memoryExecutor.execute(() -> {
                try {
                    int imported = RelationshipMemoryBridge.importAll(store, legacy);
                    if (imported > 0) getLogger().info("Memoria migrada desde YAML: " + imported + " recuerdos.");
                } catch (SQLException | RuntimeException ex) { getLogger().warning("Migración de memoria incompleta: " + ex.getMessage()); }
            });
            long minutes = Math.max(1, getConfig().getLong("memory.consolidation-interval-minutes", 60));
            long ticks = minutes * 60L * 20L;
            getServer().getScheduler().runTaskTimerAsynchronously(this, this::consolidateMemories, ticks, ticks);
            getServer().getServicesManager().register(DivineMemoryStore.class, store, this, ServicePriority.Normal);
            try { buildServices(store); }
            catch (SQLException | RuntimeException ex) {
                services = null;
                getLogger().warning("La vida autónoma de las divinidades no pudo iniciarse: " + ex.getMessage());
            }
        } catch (SQLException | RuntimeException ex) {
            memoryStore = null;
            getLogger().warning("Memoria persistente desactivada: " + ex.getMessage());
        }
    }

    private void buildServices(DivineMemoryStore store) throws SQLException {
        FileConfiguration c = getConfig();
        DivineStateStore state = new DivineStateStore(store);
        EmotionService emotions = new EmotionService(state, c.getLong("emotions.half-life-minutes", 120) * 60_000L);
        SocialGraph graph = new SocialGraph(state);
        AutonomyControl autonomy = new AutonomyControl(state);
        GoalService goals = new GoalService(store, state);
        InterestTracker interest = new InterestTracker(state, c.getDouble("interest.decay-per-day", 1.0));
        Predicate<String> active = id -> {
            try { if (!autonomy.isAutonomous(id)) return false; }
            catch (SQLException ex) { return false; }
            return recoveryService.get(id).map(r -> r.status() == DivinityRecoveryService.Status.ACTIVE).orElse(true);
        };
        DivineAwareness awareness = new DivineAwareness(store, identities, interest, emotions, active, random, getLogger());
        ChatStore chat = new ChatStore(store);
        FavorabilityService favorability = new FavorabilityService(store);
        PactService pacts = new PactService(store, favorability);
        FavorService favors = new FavorService(store, favorability);
        OfferingService offerings = new OfferingService(store, favorability, interest);
        BudgetService budget = new BudgetService(store, state, c.getDouble("sponsorship.budget-regen-fraction-per-day", 0.1));
        TransactionLedger ledger = new TransactionLedger(store);
        int recovered = ledger.recoverInterrupted();
        if (recovered > 0) getLogger().warning("Entregas interrumpidas antes del reinicio: " + recovered + " (revísalas con /aediv sponsor recent).");
        ManifestationDisplay display = new ManifestationDisplay(this);
        PlayerNotifications notifications = new PlayerNotifications(state);
        NotificationGate gate = new NotificationGate(c.getLong("manifest.min-interval-seconds", 120) * 1000L, c.getInt("manifest.max-per-hour", 6));
        ManifestationService manifest = new ManifestationService(this, store, display, gate, notifications, identities, random);
        NoticeService notices = new NoticeService(store, identities, ledger, pacts, favorability, budget, favors, c.getLong("notices.expire-hours", 48) * 3_600_000L);
        SponsorshipService sponsorship = new SponsorshipService(this, store, budget, ledger, protection, display, identities, interest, random, notices);
        PactProposer proposer = new PactProposer(this, store, state, pacts, favorability, notices, random);
        FavorProposer favorProposer = new FavorProposer(this, favorability, favors, notices, random);
        awareness.addListener(favorProposer);
        // Los favores aceptados se cumplen únicamente cuando el servidor registra el hecho correspondiente.
        awareness.addGlobalListener(obs -> {
            try {
                for (FavorService.Favor done : favors.completeMatching(obs.playerId(), obs.type(), obs.at())) {
                    String who = identities.get(done.entityId()).map(DivineProfile::displayName).orElse("Una divinidad");
                    getServer().getScheduler().runTask(this, () -> {
                        var online = getServer().getPlayer(obs.playerId());
                        if (online != null) online.sendMessage("§aHas cumplido el favor de §e" + who + "§a: " + done.description());
                    });
                }
            } catch (SQLException | RuntimeException ex) {
                getLogger().warning("Favores cumplidos: " + ex.getMessage());
            }
        });
        notices.setDeliver(sponsorship::deliver);
        noticeUi = new NoticeInventory(this, notices, identities);
        notices.setPresenter(noticeUi::present);
        getServer().getPluginManager().registerEvents(noticeUi, this);
        awareness.addListener(manifest);
        awareness.addListener(sponsorship);
        awareness.addListener(proposer);

        aiHolder.replace(buildAi());
        SocialEngine.Config socialConfig = new SocialEngine.Config(
                c.getInt("social.max-active-conversations", 2), c.getLong("social.start-cooldown-seconds", 90) * 1000L,
                c.getLong("social.min-turn-delay-seconds", 15) * 1000L, c.getLong("social.max-turn-delay-seconds", 60) * 1000L,
                c.getInt("social.min-turns", 3), c.getInt("social.max-turns", 5),
                c.getLong("social.silence-rest-minutes", 10) * 60_000L, c.getInt("social.max-line-chars", 280));
        java.util.function.BiConsumer<DivineProfile, String> liveChat = !c.getBoolean("social.broadcast-to-authorized", false) ? null
                : (speaker, text) -> getServer().getScheduler().runTask(this, () -> {
                    for (var online : getServer().getOnlinePlayers())
                        if (online.hasPermission("aetherium.divinidades.chat.read"))
                            online.sendMessage("§5[Chat divino] §d" + speaker.displayName() + "§7: §f" + text);
                });
        SocialEngine social = new SocialEngine(store, chat, state, identities, new DecisionEngine(), emotions, graph, awareness,
                autonomy, active, aiHolder, () -> !getServer().getOnlinePlayers().isEmpty(), liveChat, random, socialConfig, getLogger());
        PrivateChatService privateChat = new PrivateChatService(this, conversations, emotions, favorability, store, aiHolder,
                autonomy, active, random);
        manifest.setDirectContact((entityId, player) -> conversations.requestPrivateInvitation(entityId, player));
        DivineCardService.Settings cardSettings = new DivineCardService.Settings(
                c.getLong("card.seal-cooldown-days", 7) * 86_400_000L, c.getLong("card.stigma-cooldown-hours", 24) * 3_600_000L,
                (int) Math.max(30, Math.min(600, c.getLong("card.stigma-seconds", 300))), c.getLong("card.renew-days", 14) * 86_400_000L);
        DivineCardService cardService = new DivineCardService(store, state, identities, pacts, favorability, ledger,
                sponsorship::deliver, random, cardSettings);
        cardUi = new CardInventory(this, cardService, identities);
        getServer().getPluginManager().registerEvents(cardUi, this);
        manifest.setOnIdentified((entityId, player) -> {
            try { cardService.markKnown(entityId, player, System.currentTimeMillis()); }
            catch (SQLException | RuntimeException ex) { getLogger().warning("No se pudo registrar el conocimiento: " + ex.getMessage()); }
        });

        pacts.addListener(event -> {
            if (!event.type().equals("BROKEN") || !PactService.PLAYER.equals(event.pact().recipientKind())) return;
            try {
                UUID player = UUID.fromString(event.pact().recipientId());
                String name = getServer().getOfflinePlayer(player).getName();
                getServer().getScheduler().runTaskAsynchronously(this, () ->
                        awareness.observe(new Observation(player, name == null ? "" : name, ObservationType.PACT_BETRAYED, event.pact().conditions(), 8, event.at())));
                getServer().getScheduler().runTask(this, () -> {
                    var online = getServer().getPlayer(player);
                    String who = identities.get(event.pact().grantorId()).map(DivineProfile::displayName).orElse("Una divinidad");
                    if (online != null) display.showManifestation(online, Icon.CURSE, "«" + who + " retira su favor por el pacto roto».");
                });
            } catch (IllegalArgumentException ignored) { /* receptor sin UUID válido */ }
        });

        DivineServices bundle = new DivineServices(store, state, emotions, graph, awareness, autonomy, goals, chat, social, pacts, favors,
                favorability, offerings, budget, ledger, sponsorship, manifest, display, notifications, aiHolder, recoveryService, privateChat);
        services = bundle;
        var manager = getServer().getServicesManager();
        manager.register(DivineAwareness.class, awareness, this, ServicePriority.Normal);
        manager.register(PactService.class, pacts, this, ServicePriority.Normal);
        manager.register(FavorabilityService.class, favorability, this, ServicePriority.Normal);
        manager.register(DivineServices.class, bundle, this, ServicePriority.Normal);
        getServer().getPluginManager().registerEvents(new WorldEventListener(this, awareness), this);
        getServer().getPluginManager().registerEvents(new PendingDeliveryListener(this, sponsorship), this);

        long socialTicks = Math.max(5, c.getLong("social.tick-seconds", 30)) * 20L;
        getServer().getScheduler().runTaskTimerAsynchronously(this, () -> social.tick(System.currentTimeMillis()), 200L, socialTicks);
        getServer().getScheduler().runTaskTimerAsynchronously(this, () -> manifest.flush(System.currentTimeMillis()), 200L, 200L);
        getServer().getScheduler().runTaskTimerAsynchronously(this, () -> sponsorship.processRecurring(System.currentTimeMillis()), 6000L, 12000L);
        getServer().getScheduler().runTaskTimerAsynchronously(this, () -> {
            try {
                long now = System.currentTimeMillis();
                pacts.expireDue(now);
                favors.expireDue(now);
                notices.expireDue(now);
            } catch (SQLException | RuntimeException ex) { getLogger().warning("Caducidad de pactos y favores: " + ex.getMessage()); }
        }, 6000L, 12000L);
        // Mantenimiento diario: respaldo automático con rotación y limpieza de transcripciones y observaciones antiguas.
        getServer().getScheduler().runTaskTimerAsynchronously(this, () -> {
            try {
                long now = System.currentTimeMillis();
                String dir = c.getString("memory.backup-directory", "backups");
                if (dir.contains("..") || dir.startsWith("/") || dir.contains(":")) dir = "backups";
                if (c.getBoolean("memory.auto-backup", true))
                    com.aetherium.divinidades.memory.AutoBackup.run(store, new File(getDataFolder(), dir), c.getInt("memory.auto-backup-keep", 7), now);
                long keepMillis = Math.max(1, c.getLong("social.keep-chat-days", 30)) * 86_400_000L;
                chat.pruneClosedBefore(now - keepMillis);
                awareness.pruneSharedBefore(now - 2 * keepMillis);
            } catch (SQLException | RuntimeException ex) { getLogger().warning("Mantenimiento diario: " + ex.getMessage()); }
        }, 6000L, 1_728_000L);
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            try { for (DivineProfile p : identities.all()) goals.seed(p, System.currentTimeMillis()); }
            catch (SQLException | RuntimeException ex) { getLogger().warning("Objetivos iniciales: " + ex.getMessage()); }
        });
    }

    private AiEngine buildAi() {
        FileConfiguration c = getConfig();
        if (!c.getBoolean("ai.enabled", true)) return null;
        long timeout = Math.max(3, c.getLong("ai.timeout-seconds", 30)) * 1000L;
        String url = c.getString("ai.url", "http://127.0.0.1:11434");
        String model = c.getString("ai.model", "llama3.2:3b");
        double temperature = c.getDouble("ai.temperature", 0.8);
        InferenceProvider provider = "llamacpp".equalsIgnoreCase(c.getString("ai.provider", "ollama"))
                ? new LlamaCppProvider(url, model, temperature, timeout)
                : new OllamaProvider(url, model, temperature, timeout);
        AiEngine.Config cfg = new AiEngine.Config(Math.max(1, c.getInt("ai.max-concurrent", 1)), Math.max(1, c.getInt("ai.queue-capacity", 32)),
                c.getInt("ai.max-prompt-chars", 6000), c.getInt("ai.max-response-chars", 600), c.getInt("ai.cache-entries", 128),
                c.getLong("ai.cache-ttl-seconds", 600) * 1000L, c.getInt("ai.failures-before-offline", 3),
                c.getLong("ai.retry-backoff-seconds", 15) * 1000L, c.getLong("ai.max-backoff-seconds", 300) * 1000L);
        return new AiEngine(provider, cfg);
    }

    private void reloadAi() {
        reloadConfig();
        aiHolder.replace(buildAi());
    }

    private void registerPlayerCommands() {
        DivineServices bundle = services;
        CommandExecutor executor = bundle != null
                ? new PlayerCommands(this, identities, bundle, random, conversations)
                : (sender, command, label, args) -> { sender.sendMessage("§cEl sistema de divinidades autónomas no está disponible en este momento."); return true; };
        var noticeCommand = getCommand("divaviso");
        if (noticeCommand != null) noticeCommand.setExecutor(noticeUi != null ? noticeUi : (sender, command, label, args) -> { sender.sendMessage("§cLos avisos de divinidades no están disponibles en este momento."); return true; });
        var cardCommand = getCommand("divinidad");
        if (cardCommand != null) cardCommand.setExecutor(cardUi != null ? cardUi : (sender, command, label, args) -> { sender.sendMessage("§cLa ficha de divinidades no está disponible en este momento."); return true; });
        for (String name : new String[]{"divpact", "divfavor", "divoffer", "divclaim", "divchat", "divnotify", "divinvite", "divmsg"}) {
            var command = getCommand(name);
            if (command != null) command.setExecutor(executor);
        }
    }

    private void consolidateMemories() {
        DivineMemoryStore store = memoryStore;
        if (store == null) return;
        long now = System.currentTimeMillis();
        long cutoff = now - Math.max(1, getConfig().getLong("memory.consolidate-after-days", 7)) * 86_400_000L;
        int keep = (int) getConfig().getLong("memory.keep-importance-at-least", 7);
        int min = (int) getConfig().getLong("memory.min-episodes-to-consolidate", 20);
        try {
            for (String entity : store.entityIds()) store.consolidate(entity, cutoff, keep, min, now);
        } catch (SQLException | RuntimeException ex) { getLogger().warning("Consolidación de memoria fallida: " + ex.getMessage()); }
    }

    public DivinityRecoveryService recovery() { return recoveryService; }
    public DivinityConversationService conversations() { return conversations; }
    public DivinityRelationshipService relationships() { return relationships; }
    public DivinityPlayerEventBridge eventBridge() { return eventBridge; }
    public DivinityWorldEventBridge worldEventBridge() { return worldEventBridge; }
    public ProtectionGuard protection() { return protection; }
    public DivineIdentityRegistry identities() { return identities; }
    public DivineMemoryStore memory() { return memoryStore; }
    public DivineServices divineServices() { return services; }

    private boolean onDivinityCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("aetherium.divinidades.admin")) { sender.sendMessage("§cNo tienes permiso."); return true; }
        if (args.length == 2 && args[0].equalsIgnoreCase("fall")) {
            try {
                var r = recoveryService.beginFall(args[1]);
                sender.sendMessage("§dCaída Divina registrada para §e" + r.id() + "§d. Su esencia permanece protegida; no existe muerte definitiva.");
                sender.sendMessage("§7Recuperación prevista: " + new java.util.Date(r.completesAt()));
            } catch (RuntimeException ex) { sender.sendMessage("§c" + ex.getMessage()); }
            return true;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("relation")) {
            try {
                var relation = relationships.get(args[1], UUID.fromString(args[2]));
                sender.sendMessage("§dRelación §7con §e" + args[1] + "§7: " + relation.values());
                sender.sendMessage("§7Recuerdos registrados: §f" + relation.memories().size());
            } catch (IllegalArgumentException ex) { sender.sendMessage("§cUUID inválido."); }
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("status")) {
            var found = recoveryService.get(args[1]);
            if (found.isEmpty()) sender.sendMessage("§7No hay estado de recuperación registrado para esa entidad.");
            else {
                var r = found.get();
                long remaining = Math.max(0, (r.completesAt() - System.currentTimeMillis()) / 1000L);
                sender.sendMessage("§d" + r.id() + " §7Estado: " + r.status() + " · Tiempo restante: " + remaining + "s");
            }
            return true;
        }
        if (administration.handle(sender, args)) return true;
        if (adminExtra.handle(sender, args)) return true;
        sender.sendMessage("§eUso: /aediv fall|status|relation|identity|memory*|mind|goals|relations|events|autonomy|ai|task-reset|perf|manifest-test|pact|favor-done|sponsor|favorability|chat-status");
        return true;
    }
}
