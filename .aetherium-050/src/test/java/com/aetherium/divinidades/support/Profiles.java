package com.aetherium.divinidades.support;

import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Perfiles de prueba. */
public final class Profiles {
    private Profiles() {}

    public static DivineProfile make(String id, DivineCategory category, String domain, List<String> interests,
                                     Map<Trait, Integer> traits, long wealth) {
        return new DivineProfile(id, id.substring(0, 1).toUpperCase() + id.substring(1), category, domain, traits, interests, List.of(), List.of(), List.of(), wealth);
    }

    public static Map<Trait, Integer> traits(Object... pairs) {
        EnumMap<Trait, Integer> m = new EnumMap<>(Trait.class);
        for (int i = 0; i < pairs.length; i += 2) m.put((Trait) pairs[i], (Integer) pairs[i + 1]);
        return m;
    }

    public static DivineProfile plain(String id) {
        return make(id, DivineCategory.GODDESS, "", List.of(), Map.of(), 1000);
    }
}
