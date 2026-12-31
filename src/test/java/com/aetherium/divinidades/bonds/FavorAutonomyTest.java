package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.support.Db;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FavorAutonomyTest {
    @TempDir Path dir;
    DivineMemoryStore store;
    FavorabilityService favorability;
    FavorService favors;
    final UUID player = UUID.randomUUID();

    @BeforeEach void open() throws Exception {
        store = Db.open(dir);
        favorability = new FavorabilityService(store);
        favors = new FavorService(store, favorability);
    }
    @AfterEach void close() throws Exception { store.close(); }

    @Test void favorPlanMatchesDivinityNature() {
        assertEquals(FavorService.Kind.JOIN_EXPEDITION,
                FavorPlan.forProfile(Profiles.make("guerrero", DivineCategory.GOD, "guerra", List.of(), Map.of(), 0)).kind());
        assertEquals(FavorService.Kind.HELP_ENTITY,
                FavorPlan.forProfile(Profiles.make("sanadora", DivineCategory.GODDESS, "protección", List.of(), Map.of(), 0)).kind());
        FavorPlan explorer = FavorPlan.forProfile(Profiles.make("viajera", DivineCategory.CONSTELLATION, "exploración", List.of(), Map.of(), 0));
        assertEquals(FavorService.Kind.INVESTIGATE, explorer.kind());
        assertTrue(explorer.description().startsWith("Explora"));
    }

    @Test void acceptedFavorCompletesOnlyFromMatchingServerObservation() throws Exception {
        FavorService.Favor f = favors.ask("sanadora", player, FavorService.Kind.HELP_ENTITY, "Ayuda a otros viajeros", 0, 1000);
        assertTrue(favors.completeMatching(player, ObservationType.HELPED_OTHERS, 1500).isEmpty());
        favors.accept(f.id(), player, 2000);
        assertTrue(favors.completeMatching(player, ObservationType.EXPLORED_WORLD, 2500).isEmpty());
        List<FavorService.Favor> done = favors.completeMatching(player, ObservationType.HELPED_OTHERS, 3000);
        assertEquals(1, done.size());
        assertEquals(FavorService.Status.DONE, done.get(0).status());
        assertEquals(1, favorability.count("sanadora", player, FavorKind.FAVOR_DONE));
        assertTrue(favors.completeMatching(player, ObservationType.HELPED_OTHERS, 3500).isEmpty());
    }

    @Test void unacceptedFavorCanExpireWithoutPenalty() throws Exception {
        FavorService.Favor f = favors.ask("sanadora", player, FavorService.Kind.HELP_ENTITY, "Ayuda", 0, 1000);
        assertTrue(favors.expireUnaccepted(f.id()));
        assertEquals(FavorService.Status.EXPIRED, favors.byId(f.id()).orElseThrow().status());
        assertEquals(0, favorability.count("sanadora", player, FavorKind.FAVOR_FAILED));
    }
}
