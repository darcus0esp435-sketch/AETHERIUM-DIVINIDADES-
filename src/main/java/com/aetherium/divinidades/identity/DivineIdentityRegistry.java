package com.aetherium.divinidades.identity;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;
import java.util.logging.Logger;

/** Registro de identidades divinas. Se lee de identities.yml; un perfil inválido se omite sin detener el servidor. */
public final class DivineIdentityRegistry {
    private final Map<String, DivineProfile> profiles = new TreeMap<>();
    private final Map<String, CardInfo> cards = new TreeMap<>();

    /** Carga el archivo y devuelve cuántos perfiles válidos quedaron registrados. Si el archivo no se puede leer, se conservan los perfiles actuales. */
    public synchronized int load(File file, Logger log) {
        if (file == null || !file.exists()) { profiles.clear(); cards.clear(); return 0; }
        Map<String, DivineProfile> fresh = new TreeMap<>();
        Map<String, CardInfo> freshCards = new TreeMap<>();
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            ConfigurationSection root = yaml.getConfigurationSection("divinities");
            if (root != null) {
                for (String key : root.getKeys(false)) {
                    ConfigurationSection section = root.getConfigurationSection(key);
                    if (section == null) continue;
                    try {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> data = (Map<String, Object>) toPlain(section);
                        DivineProfile profile = DivineProfile.fromMap(key.toLowerCase(Locale.ROOT), data);
                        fresh.put(profile.id(), profile);
                        freshCards.put(profile.id(), CardInfo.fromMap(data.get("card")));
                    } catch (RuntimeException ex) {
                        log.warning("Identidad divina omitida (" + key + "): " + ex.getMessage());
                    }
                }
            }
        } catch (RuntimeException ex) {
            log.warning("No se pudo leer identities.yml; se conservan las identidades actuales: " + ex.getMessage());
            return profiles.size();
        }
        profiles.clear();
        profiles.putAll(fresh);
        cards.clear();
        cards.putAll(freshCards);
        return profiles.size();
    }

    public synchronized void register(DivineProfile profile) { profiles.put(profile.id(), Objects.requireNonNull(profile)); }
    public synchronized CardInfo card(String id) { return cards.getOrDefault(id, CardInfo.EMPTY); }
    public synchronized void register(DivineProfile profile, CardInfo card) { register(profile); cards.put(profile.id(), card == null ? CardInfo.EMPTY : card); }
    public synchronized Optional<DivineProfile> get(String id) { return Optional.ofNullable(profiles.get(id)); }
    public synchronized List<DivineProfile> all() { return List.copyOf(profiles.values()); }

    private static Object toPlain(Object value) {
        if (value instanceof ConfigurationSection section) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : section.getValues(false).entrySet())
                out.put(entry.getKey(), toPlain(entry.getValue()));
            return out;
        }
        return value;
    }
}
