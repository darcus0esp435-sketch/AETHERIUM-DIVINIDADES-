package com.aetherium.divinidades.identity;

import java.util.*;
import java.util.regex.Pattern;

/** Identidad y personalidad base de una divinidad. Es inmutable y se valida al construirse. */
public record DivineProfile(String id, String displayName, DivineCategory category, String domain,
                            Map<Trait, Integer> traits, List<String> interests, List<String> dislikes,
                            List<String> fears, List<String> goals, long wealthAc) {
    public static final Pattern ID = Pattern.compile("[a-z0-9_.:-]{2,96}");
    public static final int DEFAULT_TRAIT = 50;

    public DivineProfile {
        if (id == null || !ID.matcher(id).matches()) throw new IllegalArgumentException("ID de divinidad inválido.");
        if (displayName == null || displayName.isBlank()) throw new IllegalArgumentException("Nombre de divinidad requerido: " + id);
        displayName = displayName.trim();
        Objects.requireNonNull(category, "category");
        domain = domain == null ? "" : domain.trim();
        EnumMap<Trait, Integer> complete = new EnumMap<>(Trait.class);
        for (Trait trait : Trait.values()) complete.put(trait, DEFAULT_TRAIT);
        if (traits != null) {
            for (Map.Entry<Trait, Integer> entry : traits.entrySet()) {
                Integer value = Objects.requireNonNull(entry.getValue(), "trait value");
                if (value < 0 || value > 100) throw new IllegalArgumentException("Rasgo fuera de rango 0-100 en " + id + ": " + entry.getKey());
                complete.put(entry.getKey(), value);
            }
        }
        traits = Map.copyOf(complete);
        interests = interests == null ? List.of() : List.copyOf(interests);
        dislikes = dislikes == null ? List.of() : List.copyOf(dislikes);
        fears = fears == null ? List.of() : List.copyOf(fears);
        goals = goals == null ? List.of() : List.copyOf(goals);
        if (wealthAc < 0) throw new IllegalArgumentException("La riqueza no puede ser negativa: " + id);
    }

    public int trait(Trait trait) { return traits.get(trait); }

    /** Construye un perfil desde datos simples (mapas, listas y números), por ejemplo los leídos de un YAML. */
    public static DivineProfile fromMap(String id, Map<String, ?> data) {
        Objects.requireNonNull(data, "data");
        Map<Trait, Integer> traits = new EnumMap<>(Trait.class);
        Object rawTraits = data.get("traits");
        if (rawTraits instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Trait trait;
                try { trait = Trait.valueOf(String.valueOf(entry.getKey()).trim().toUpperCase(Locale.ROOT)); }
                catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Rasgo desconocido en " + id + ": " + entry.getKey()); }
                if (!(entry.getValue() instanceof Number number))
                    throw new IllegalArgumentException("Valor de rasgo inválido en " + id + ": " + entry.getKey());
                traits.put(trait, number.intValue());
            }
        }
        DivineCategory category;
        try { category = DivineCategory.valueOf(text(data.get("category")).toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Categoría inválida en " + id + "."); }
        long wealth = data.get("wealth-ac") instanceof Number n ? n.longValue() : 0L;
        return new DivineProfile(id, text(data.get("name")), category, text(data.get("domain")), traits,
                strings(data.get("interests")), strings(data.get("dislikes")), strings(data.get("fears")),
                strings(data.get("goals")), wealth);
    }

    private static String text(Object value) { return value == null ? "" : String.valueOf(value).trim(); }

    private static List<String> strings(Object value) {
        if (!(value instanceof Collection<?> collection)) return List.of();
        List<String> out = new ArrayList<>();
        for (Object item : collection) {
            String s = text(item);
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }
}
