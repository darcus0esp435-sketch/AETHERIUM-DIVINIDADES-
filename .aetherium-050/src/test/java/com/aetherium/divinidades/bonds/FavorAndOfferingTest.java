package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.awareness.InterestTracker;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.state.DivineStateStore;
import com.aetherium.divinidades.support.Db;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FavorAndOfferingTest {
    private static final long DAY = 86_400_000L;
    @TempDir Path dir;
    DivineMemoryStore store;
    FavorabilityService favorability;
    UUID player = UUID.randomUUID();

    @BeforeEach void open() throws Exception { store = Db.open(dir); favorability = new FavorabilityService(store); }
    @AfterEach void close() throws Exception { store.close(); }

    @Test void favorsAreNotRepetitiveAndAreRememberedWhenDone() throws Exception {
        FavorService favors = new FavorService(store, favorability);
        FavorService.Favor f = favors.ask("aelyra", player, FavorService.Kind.DELIVER_MESSAGE, "Lleva este mensaje", 0, 1000);
        assertEquals(FavorService.Status.PENDING, f.status());
        assertThrows(IllegalStateException.class, () -> favors.ask("aelyra", player, FavorService.Kind.RECOVER_ITEM, "Otro", 0, 2000));
        assertEquals(FavorService.Status.ACCEPTED, favors.accept(f.id(), player, 3000).status());
        assertThrows(IllegalArgumentException.class, () -> favors.accept(f.id(), UUID.randomUUID(), 3100));
        assertEquals(FavorService.Status.DONE, favors.complete(f.id(), 4000).status());
        assertEquals(1, favorability.count("aelyra", player, FavorKind.FAVOR_DONE));
        assertThrows(IllegalStateException.class, () -> favors.ask("aelyra", player, FavorService.Kind.INVESTIGATE, "Más", 0, 5000));
        assertEquals(FavorService.Status.PENDING, favors.ask("aelyra", player, FavorService.Kind.INVESTIGATE, "Más tarde", 0, 1000 + 4 * DAY).status());
    }

    @Test void declinedAndExpiredFavorsAreHandled() throws Exception {
        FavorService favors = new FavorService(store, favorability);
        FavorService.Favor f = favors.ask("aelyra", player, FavorService.Kind.PROTECT_PLACE, "Protege el templo", 5000, 1000);
        assertEquals(1, favors.expireDue(6000));
        assertEquals(FavorService.Status.EXPIRED, favors.byId(f.id()).orElseThrow().status());
        UUID other = UUID.randomUUID();
        FavorService.Favor g = favors.ask("aelyra", other, FavorService.Kind.HELP_ENTITY, "Ayuda", 5000, 1000);
        favors.accept(g.id(), other, 2000);
        assertEquals(1, favors.expireDue(6000));
        assertEquals(1, favorability.count("aelyra", other, FavorKind.FAVOR_FAILED));
        assertEquals(FavorService.Status.DECLINED, favors.decline(favors.ask("zeus", other, FavorService.Kind.INTERCEDE, "Intercede", 0, 1000).id(), other, 3000).status());
    }

    @Test void proudDivinitiesAskOnlyThoseTheyRespect() {
        DivineProfile proud = Profiles.make("orgullosa", DivineCategory.GOD, "", List.of(), Profiles.traits(Trait.PRIDE, 90), 0);
        DivineProfile humble = Profiles.make("humilde", DivineCategory.GOD, "", List.of(), Profiles.traits(Trait.PRIDE, 10), 0);
        assertFalse(FavorService.worthAsking(proud, InterestLevel.INTEREST, 0));
        assertTrue(FavorService.worthAsking(proud, InterestLevel.HIGH_INTEREST, 0));
        assertTrue(FavorService.worthAsking(humble, InterestLevel.INTEREST, 0));
        assertFalse(FavorService.worthAsking(humble, InterestLevel.FASCINATION, -50));
    }

    @Test void offeringReactionDependsOnTastes() {
        DivineProfile smith = new DivineProfile("herrero", "Herrero", DivineCategory.GOD, "forja", Profiles.traits(Trait.PRIDE, 50),
                List.of("diamantes", "forja"), List.of("pescado"), List.of(), List.of(), 0);
        OfferingEvaluator.Result liked = OfferingEvaluator.evaluate(smith, "DIAMOND", 1);
        OfferingEvaluator.Result neutral = OfferingEvaluator.evaluate(smith, "DIRT", 1);
        OfferingEvaluator.Result disliked = OfferingEvaluator.evaluate(smith, "COOKED_FISH", 1);
        assertEquals(OfferingEvaluator.Reaction.LIKED, liked.reaction());
        assertEquals(OfferingEvaluator.Reaction.NEUTRAL, neutral.reaction());
        assertEquals(OfferingEvaluator.Reaction.DISLIKED, disliked.reaction());
        assertTrue(liked.favorWeight() > neutral.favorWeight());
    }

    @Test void offeringsImproveTheRelationButNeverCreateAPact() throws Exception {
        DivineProfile smith = new DivineProfile("herrero", "Herrero", DivineCategory.GOD, "forja", Profiles.traits(Trait.PRIDE, 50),
                List.of("diamantes"), List.of("pescado"), List.of(), List.of(), 0);
        DivineStateStore state = new DivineStateStore(store);
        InterestTracker interest = new InterestTracker(state, 1.0);
        PactService pacts = new PactService(store, favorability);
        OfferingService offerings = new OfferingService(store, favorability, interest);
        offerings.offer(smith, player, "Marta", "DIAMOND", 3, 1000);
        offerings.offer(smith, player, "Marta", "COD_FISH", 1, 2000);
        assertEquals(2, favorability.count("herrero", player, FavorKind.OFFERING));
        assertEquals(1, favorability.count("herrero", player, FavorKind.DISPLEASED));
        assertTrue(interest.score("herrero", player, 2000) > 0);
        assertTrue(pacts.forRecipient(player.toString(), 10).isEmpty());
        assertTrue(store.recent("herrero", 10).stream().anyMatch(e -> e.kind().equals("OFFERING")));
    }

    @Test void pactTermsReflectPersonality() {
        DivineProfile proud = Profiles.make("orgullosa", DivineCategory.GODDESS, "protección", List.of(), Profiles.traits(Trait.PRIDE, 90, Trait.CONFIDENCE, 80), 0);
        PactTerms t = PactTerms.forProfile(proud, InterestLevel.FASCINATION);
        assertTrue(t.obligations().contains("valor"));
        assertTrue(t.benefits().contains("protección"));
        assertEquals(0, t.durationMillis());
        PactTerms temp = PactTerms.forProfile(proud, InterestLevel.HIGH_INTEREST);
        assertEquals(14 * DAY, temp.durationMillis());
    }
}
