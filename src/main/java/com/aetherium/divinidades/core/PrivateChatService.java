package com.aetherium.divinidades.core;

import com.aetherium.divinidades.DivinityConversationService;
import com.aetherium.divinidades.ai.AiHolder;
import com.aetherium.divinidades.ai.InferenceRequest;
import com.aetherium.divinidades.ai.LocalLineGenerator;
import com.aetherium.divinidades.ai.OutputFilter;
import com.aetherium.divinidades.ai.PromptBuilder;
import com.aetherium.divinidades.bonds.FavorabilityService;
import com.aetherium.divinidades.emotions.EmotionService;
import com.aetherium.divinidades.emotions.EmotionalState;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.state.AutonomyControl;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Mensajes privados entre un jugador y una divinidad. Solo existen después de que la invitación se presente y se acepte
 * (lo garantiza DivinityConversationService). La divinidad responde de forma asíncrona con su memoria, su ánimo y lo que
 * siente por el jugador; sin IA usa su alternativa local. Observar una conversación pública nunca la vuelve privada.
 */
public final class PrivateChatService {
    private static final long MIN_INTERVAL_MILLIS = 3_000L;
    private static final int MAX_CHARS = 240;

    private final JavaPlugin plugin;
    private final DivinityConversationService conversations;
    private final EmotionService emotions;
    private final FavorabilityService favorability;
    private final DivineMemoryStore store;
    private final AiHolder ai;
    private final AutonomyControl autonomy;
    private final Predicate<String> isActive;
    private final Random random;
    private final Map<String, Long> lastMessage = new ConcurrentHashMap<>();

    public PrivateChatService(JavaPlugin plugin, DivinityConversationService conversations, EmotionService emotions,
                              FavorabilityService favorability, DivineMemoryStore store, AiHolder ai,
                              AutonomyControl autonomy, Predicate<String> isActive, Random random) {
        this.plugin = plugin; this.conversations = conversations; this.emotions = emotions; this.favorability = favorability;
        this.store = store; this.ai = ai; this.autonomy = autonomy; this.isActive = isActive; this.random = random;
    }

    /** Envía el mensaje del jugador y programa la respuesta de la divinidad. Puede llamarse desde el hilo principal. */
    public void send(Player player, DivineProfile profile, String text) {
        String clean = text == null ? "" : text.strip();
        if (clean.isEmpty()) { player.sendMessage("§cEscribe un mensaje."); return; }
        if (clean.length() > MAX_CHARS) { player.sendMessage("§cEl mensaje es demasiado largo (máximo " + MAX_CHARS + " caracteres)."); return; }
        String key = profile.id() + ":" + player.getUniqueId();
        long now = System.currentTimeMillis();
        Long last = lastMessage.get(key);
        if (last != null && now - last < MIN_INTERVAL_MILLIS) { player.sendMessage("§7Dale un momento para responder."); return; }
        lastMessage.put(key, now);
        UUID uuid = player.getUniqueId();
        String playerName = player.getName();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                conversations.sendPrivatePlayerMessage(profile.id(), uuid, clean);
            } catch (IllegalStateException | IllegalArgumentException ex) {
                player.sendMessage("§c" + ex.getMessage());
                return;
            }
            try {
                if (!isActive.test(profile.id())) {
                    player.sendMessage("§7" + profile.displayName() + " no responde: su manifestación ha desaparecido temporalmente.");
                    return;
                }
                generate(profile, uuid, playerName).thenAccept(line -> {
                    try {
                        conversations.sendPrivateEntityMessage(profile.id(), uuid, profile.displayName(), line);
                        long delay = Math.max(0, plugin.getConfig().getLong("private-chat.reply-delay-ticks", 40));
                        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                            if (player.isOnline()) player.sendMessage("§5[Privado] §d" + profile.displayName() + "§7: §f" + line);
                        }, delay);
                    } catch (IllegalStateException | IllegalArgumentException ex) {
                        plugin.getLogger().warning("Respuesta privada descartada: " + ex.getMessage());
                    }
                });
            } catch (SQLException | RuntimeException ex) {
                plugin.getLogger().warning("Chat privado: " + ex.getMessage());
            }
        });
    }

    private CompletableFuture<String> generate(DivineProfile profile, UUID player, String playerName) throws SQLException {
        long now = System.currentTimeMillis();
        EmotionalState mood = emotions.get(profile.id(), now);
        String local = LocalLineGenerator.line(profile, mood.dominant(), "lo que me cuentas", random);
        if (autonomy.isAiSuspended(profile.id())) return CompletableFuture.completedFuture(local);
        int favor = favorability.score(profile, player, now);
        List<String> history = new ArrayList<>();
        List<DivinityConversationService.Message> thread = conversations.privateMessages(profile.id(), player);
        for (DivinityConversationService.Message m : thread.subList(Math.max(0, thread.size() - 8), thread.size()))
            history.add((m.senderType() == DivinityConversationService.SenderType.PLAYER ? playerName : profile.displayName()) + ": " + m.body());
        List<String> memories = new ArrayList<>();
        for (DivineMemoryStore.Episode e : store.aboutSubject(profile.id(), player.toString(), 4)) memories.add(e.summary());
        String prompt = PromptBuilder.privateReply(profile, mood.dominant(), playerName, favor, history, memories);
        return ai.submit(new InferenceRequest(prompt, 120, 2, false))
                .thenApply(opt -> opt.flatMap(t -> OutputFilter.clean(t, profile.displayName(), 280)).orElse(local));
    }
}
