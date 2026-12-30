package com.aetherium.divinidades;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

/** Persistent relationship memory; it never changes Aevian's protection against permanent death. */
public final class DivinityRelationshipService {
    public enum Feeling { TRUST, AFFECTION, RESPECT, RIVALRY, RESENTMENT, FEAR }
    public record MemoryEvent(String id, String entityId, UUID playerId, String event,
                              long occurredAt, Map<String, String> details) {
        public MemoryEvent {
            Objects.requireNonNull(id); Objects.requireNonNull(entityId);
            Objects.requireNonNull(playerId); Objects.requireNonNull(event);
            details = details == null ? Map.of() : Map.copyOf(details);
        }
    }
    public record Relationship(Map<Feeling, Integer> values, List<MemoryEvent> memories) {
        public Relationship { values = Map.copyOf(values); memories = List.copyOf(memories); }
    }

    private final JavaPlugin plugin;
    private final File file;
    private final Map<String, Relationship> relationships = new HashMap<>();
    private volatile Consumer<MemoryEvent> memorySink;

    public DivinityRelationshipService(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin);
        this.file = new File(plugin.getDataFolder(), "divinity-relationships.yml");
    }

    public synchronized void load() {
        relationships.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("relationships");
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) continue;
            try {
                String entityId = s.getString("entity-id");
                UUID playerId = UUID.fromString(s.getString("player-id"));
                EnumMap<Feeling, Integer> values = new EnumMap<>(Feeling.class);
                ConfigurationSection scores = s.getConfigurationSection("scores");
                if (scores != null) for (String raw : scores.getKeys(false)) {
                    try { values.put(Feeling.valueOf(raw), Math.max(-100, Math.min(100, scores.getInt(raw)))); }
                    catch (IllegalArgumentException ignored) {}
                }
                List<MemoryEvent> memories = new ArrayList<>();
                ConfigurationSection events = s.getConfigurationSection("memories");
                if (events != null) for (String eventId : events.getKeys(false)) {
                    ConfigurationSection e = events.getConfigurationSection(eventId);
                    if (e == null) continue;
                    Map<String, String> details = new HashMap<>();
                    ConfigurationSection detailSection = e.getConfigurationSection("details");
                    if (detailSection != null) for (String detail : detailSection.getKeys(false))
                        details.put(detail, detailSection.getString(detail, ""));
                    memories.add(new MemoryEvent(eventId, entityId, playerId, e.getString("event", ""),
                            e.getLong("occurred-at"), details));
                }
                relationships.put(key, new Relationship(values, memories));
            } catch (RuntimeException ex) { plugin.getLogger().warning("Memoria relacional inválida: " + key); }
        }
    }

    public synchronized Relationship record(String entityId, UUID playerId, MemoryEvent event,
                                             Feeling feeling, int change) {
        if (entityId == null || entityId.isBlank() || playerId == null || event == null || feeling == null)
            throw new IllegalArgumentException("Relación y memoria incompletas.");
        if (!entityId.equals(event.entityId()) || !playerId.equals(event.playerId()))
            throw new IllegalArgumentException("El evento no coincide con la entidad y el jugador indicados.");
        String key = key(entityId, playerId);
        Relationship old = relationships.getOrDefault(key, new Relationship(Map.of(), List.of()));
        EnumMap<Feeling, Integer> scores = new EnumMap<>(Feeling.class);
        scores.putAll(old.values());
        scores.put(feeling, Math.max(-100, Math.min(100, scores.getOrDefault(feeling, 0) + change)));
        List<MemoryEvent> memories = new ArrayList<>(old.memories());
        memories.add(event);
        if (memories.size() > 500) memories.remove(0);
        Relationship updated = new Relationship(scores, memories);
        relationships.put(key, updated);
        save();
        Consumer<MemoryEvent> sink = memorySink;
        if (sink != null) {
            try { sink.accept(event); }
            catch (RuntimeException ex) { plugin.getLogger().warning("No se pudo enviar el recuerdo a la memoria persistente: " + ex.getMessage()); }
        }
        return updated;
    }

    /** Receptor opcional de cada recuerdo nuevo (la memoria persistente). Pasar null lo desactiva. */
    public void setMemorySink(Consumer<MemoryEvent> sink) { this.memorySink = sink; }

    /** Todos los recuerdos cargados, para migrarlos a la base de datos. */
    public synchronized List<MemoryEvent> allMemories() {
        List<MemoryEvent> out = new ArrayList<>();
        for (Relationship r : relationships.values()) out.addAll(r.memories());
        return out;
    }

    public synchronized Relationship get(String entityId, UUID playerId) {
        return relationships.getOrDefault(key(entityId, playerId), new Relationship(Map.of(), List.of()));
    }

    public synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (var entry : relationships.entrySet()) {
            Relationship relationship = entry.getValue();
            if (relationship.memories().isEmpty()) continue;
            MemoryEvent first = relationship.memories().get(0);
            String p = "relationships." + entry.getKey();
            y.set(p + ".entity-id", first.entityId());
            y.set(p + ".player-id", first.playerId().toString());
            for (var score : relationship.values().entrySet()) y.set(p + ".scores." + score.getKey().name(), score.getValue());
            for (MemoryEvent event : relationship.memories()) {
                String ep = p + ".memories." + event.id();
                y.set(ep + ".event", event.event()); y.set(ep + ".occurred-at", event.occurredAt());
                for (var detail : event.details().entrySet()) y.set(ep + ".details." + detail.getKey(), detail.getValue());
            }
        }
        try {
            if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs())
                throw new IOException("No se pudo crear el directorio del plugin.");
            y.save(file);
        } catch (IOException ex) { plugin.getLogger().severe("No se pudo guardar memoria relacional: " + ex.getMessage()); }
    }

    private static String key(String entityId, UUID playerId) {
        Objects.requireNonNull(entityId); Objects.requireNonNull(playerId);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(entityId.getBytes(StandardCharsets.UTF_8))
                + "_" + playerId;
    }
}
