package com.aetherium.divinidades;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/** Server-owned divine/public/private conversation storage. Players cannot post to the universal divine channel. */
public final class DivinityConversationService {
    public enum SenderType { ENTITY, PLAYER, SYSTEM }
    public enum InvitationState { PENDING, ACCEPTED, REJECTED }
    public record Message(String id, String channel, String entityId, UUID playerId, SenderType senderType,
                          String senderName, String body, long createdAt) {}
    public record Invitation(String id, String entityId, UUID playerId, InvitationState state, long createdAt) {}

    private static final int MAX_MESSAGES_PER_THREAD = 200;
    private final JavaPlugin plugin;
    private final File file;
    private final DivinityRelationshipService relationships;
    private final List<Message> publicDivineMessages = new ArrayList<>();
    private final Map<UUID, List<Message>> notifications = new HashMap<>();
    private final Map<String, List<Message>> privateThreads = new HashMap<>();
    private final Map<String, Invitation> invitations = new HashMap<>();

    public DivinityConversationService(JavaPlugin plugin) { this(plugin, null); }

    public DivinityConversationService(JavaPlugin plugin, DivinityRelationshipService relationships) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "divinity-chat.yml");
        this.relationships = relationships;
    }

    public synchronized void load() {
        publicDivineMessages.clear(); notifications.clear(); privateThreads.clear(); invitations.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        loadMessages(y.getConfigurationSection("public-divinities"), publicDivineMessages);
        ConfigurationSection noticeRoot = y.getConfigurationSection("notifications");
        if (noticeRoot != null) for (String raw : noticeRoot.getKeys(false)) {
            try {
                UUID playerId = UUID.fromString(raw);
                List<Message> list = new ArrayList<>();
                loadMessages(noticeRoot.getConfigurationSection(raw), list);
                notifications.put(playerId, list);
            } catch (IllegalArgumentException ignored) {}
        }
        ConfigurationSection privateRoot = y.getConfigurationSection("private-threads");
        if (privateRoot != null) for (String key : privateRoot.getKeys(false)) {
            List<Message> list = new ArrayList<>();
            loadMessages(privateRoot.getConfigurationSection(key), list);
            privateThreads.put(key, list);
        }
        ConfigurationSection inviteRoot = y.getConfigurationSection("invitations");
        if (inviteRoot != null) for (String id : inviteRoot.getKeys(false)) {
            ConfigurationSection s = inviteRoot.getConfigurationSection(id);
            if (s == null) continue;
            try {
                invitations.put(id, new Invitation(id, s.getString("entity-id"),
                        UUID.fromString(s.getString("player-id")), InvitationState.valueOf(s.getString("state", "PENDING")),
                        s.getLong("created-at")));
            } catch (RuntimeException ex) { plugin.getLogger().warning("Invitación privada inválida: " + id); }
        }
    }

    /** Only a server-side entity AI/service may call this method. */
    public synchronized Message postDivinityPublicMessage(String entityId, String entityName, String body) {
        requireText(entityId, "entityId"); requireText(entityName, "entityName"); requireText(body, "body");
        Message message = new Message(UUID.randomUUID().toString(), "DIVINITIES", entityId, null,
                SenderType.ENTITY, entityName, body, System.currentTimeMillis());
        append(publicDivineMessages, message);
        save();
        return message;
    }

    /** Player-facing notice; this never grants access to a private conversation. */
    public synchronized Message notifyPlayer(UUID playerId, String senderName, String body) {
        Objects.requireNonNull(playerId, "playerId"); requireText(senderName, "senderName"); requireText(body, "body");
        Message message = new Message(UUID.randomUUID().toString(), "NOTIFICATIONS", "", playerId,
                SenderType.SYSTEM, senderName, body, System.currentTimeMillis());
        append(notifications.computeIfAbsent(playerId, ignored -> new ArrayList<>()), message);
        save();
        return message;
    }

    /** The entity initiates; the player must explicitly accept before a private tab exists. */
    public synchronized Invitation requestPrivateInvitation(String entityId, UUID playerId) {
        requireText(entityId, "entityId"); Objects.requireNonNull(playerId, "playerId");
        Optional<Invitation> existing = invitations.values().stream()
                .filter(i -> i.entityId().equals(entityId) && i.playerId().equals(playerId)
                        && i.state() == InvitationState.PENDING).findFirst();
        if (existing.isPresent()) return existing.get();
        Invitation invitation = new Invitation(UUID.randomUUID().toString(), entityId, playerId,
                InvitationState.PENDING, System.currentTimeMillis());
        invitations.put(invitation.id(), invitation);
        save();
        return invitation;
    }

    public synchronized Invitation respondToInvitation(String invitationId, UUID playerId, boolean accepted) {
        Invitation old = invitations.get(invitationId);
        if (old == null || !old.playerId().equals(playerId) || old.state() != InvitationState.PENDING)
            throw new IllegalStateException("La invitación no existe, no te pertenece o ya fue respondida.");
        Invitation updated = new Invitation(old.id(), old.entityId(), old.playerId(),
                accepted ? InvitationState.ACCEPTED : InvitationState.REJECTED, old.createdAt());
        invitations.put(invitationId, updated);
        remember(old.entityId(), playerId, accepted ? "PRIVATE_INVITATION_ACCEPTED" : "PRIVATE_INVITATION_REJECTED", Map.of("invitation-id", invitationId));
        save();
        return updated;
    }

    /** A player can write only to an accepted one-to-one thread, never to the universal divine chat. */
    public synchronized Message sendPrivatePlayerMessage(String entityId, UUID playerId, String body) {
        requireText(entityId, "entityId"); Objects.requireNonNull(playerId, "playerId"); requireText(body, "body");
        boolean accepted = invitations.values().stream().anyMatch(i -> i.entityId().equals(entityId)
                && i.playerId().equals(playerId) && i.state() == InvitationState.ACCEPTED);
        if (!accepted) throw new IllegalStateException("No tienes una conversación privada aceptada con esta entidad.");
        String key = threadKey(entityId, playerId);
        Message message = new Message(UUID.randomUUID().toString(), "PRIVATE", entityId, playerId,
                SenderType.PLAYER, "Jugador", body, System.currentTimeMillis());
        append(privateThreads.computeIfAbsent(key, ignored -> new ArrayList<>()), message);
        remember(entityId, playerId, "PRIVATE_PLAYER_MESSAGE", Map.of("message", body));
        save();
        return message;
    }

    /** Entity AI may answer only inside the player's accepted private thread. */
    public synchronized Message sendPrivateEntityMessage(String entityId, UUID playerId, String entityName, String body) {
        requireText(entityId, "entityId"); Objects.requireNonNull(playerId, "playerId");
        requireText(entityName, "entityName"); requireText(body, "body");
        boolean accepted = invitations.values().stream().anyMatch(i -> i.entityId().equals(entityId)
                && i.playerId().equals(playerId) && i.state() == InvitationState.ACCEPTED);
        if (!accepted) throw new IllegalStateException("La conversación privada no fue aceptada.");
        String key = threadKey(entityId, playerId);
        Message message = new Message(UUID.randomUUID().toString(), "PRIVATE", entityId, playerId,
                SenderType.ENTITY, entityName, body, System.currentTimeMillis());
        append(privateThreads.computeIfAbsent(key, ignored -> new ArrayList<>()), message);
        remember(entityId, playerId, "PRIVATE_ENTITY_MESSAGE", Map.of("message", body));
        save();
        return message;
    }

    public synchronized List<Message> publicDivinityMessages() { return List.copyOf(publicDivineMessages); }
    public synchronized List<Message> notifications(UUID playerId) { return List.copyOf(notifications.getOrDefault(playerId, List.of())); }
    public synchronized List<Message> privateMessages(String entityId, UUID playerId) {
        return List.copyOf(privateThreads.getOrDefault(threadKey(entityId, playerId), List.of()));
    }
    public synchronized List<Invitation> invitations(UUID playerId) {
        return invitations.values().stream().filter(i -> i.playerId().equals(playerId))
                .sorted(Comparator.comparingLong(Invitation::createdAt)).collect(Collectors.toUnmodifiableList());
    }

    private void remember(String entityId, UUID playerId, String event, Map<String, String> details) {
        if (relationships == null) return;
        long now = System.currentTimeMillis();
        relationships.record(entityId, playerId,
                new DivinityRelationshipService.MemoryEvent(UUID.randomUUID().toString(), entityId, playerId, event, now, details),
                DivinityRelationshipService.Feeling.RESPECT, 0);
    }

    private void loadMessages(ConfigurationSection root, List<Message> out) {
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            try {
                String rawPlayer = s.getString("player-id", "");
                out.add(new Message(id, s.getString("channel", ""), s.getString("entity-id", ""),
                        rawPlayer.isBlank() ? null : UUID.fromString(rawPlayer),
                        SenderType.valueOf(s.getString("sender-type", "SYSTEM")),
                        s.getString("sender-name", "AETHERIUM"), s.getString("body", ""), s.getLong("created-at")));
            } catch (RuntimeException ignored) {}
        }
        out.sort(Comparator.comparingLong(Message::createdAt));
    }

    private void append(List<Message> list, Message message) {
        list.add(message);
        while (list.size() > MAX_MESSAGES_PER_THREAD) list.remove(0);
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        writeMessages(y, "public-divinities", publicDivineMessages);
        for (var entry : notifications.entrySet()) writeMessages(y, "notifications." + entry.getKey(), entry.getValue());
        for (var entry : privateThreads.entrySet()) writeMessages(y, "private-threads." + entry.getKey(), entry.getValue());
        for (Invitation i : invitations.values()) {
            String p = "invitations." + i.id();
            y.set(p + ".entity-id", i.entityId()); y.set(p + ".player-id", i.playerId().toString());
            y.set(p + ".state", i.state().name()); y.set(p + ".created-at", i.createdAt());
        }
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) { plugin.getLogger().severe("No se pudo guardar divinity-chat.yml: " + ex.getMessage()); }
    }

    private void writeMessages(YamlConfiguration y, String path, List<Message> messages) {
        for (Message m : messages) {
            String p = path + "." + m.id();
            y.set(p + ".channel", m.channel()); y.set(p + ".entity-id", m.entityId());
            y.set(p + ".player-id", m.playerId() == null ? "" : m.playerId().toString());
            y.set(p + ".sender-type", m.senderType().name()); y.set(p + ".sender-name", m.senderName());
            y.set(p + ".body", m.body()); y.set(p + ".created-at", m.createdAt());
        }
    }

    private static String threadKey(String entityId, UUID playerId) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString((entityId + "|" + playerId).getBytes(StandardCharsets.UTF_8));
    }
    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(field + " es obligatorio.");
    }
}
