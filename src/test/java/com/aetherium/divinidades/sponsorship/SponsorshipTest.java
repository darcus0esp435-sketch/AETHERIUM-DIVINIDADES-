package com.aetherium.divinidades.sponsorship;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.manifest.Icon;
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
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SponsorshipTest {
    @TempDir Path dir;
    DivineMemoryStore store;
    UUID player = UUID.randomUUID();

    @BeforeEach void open() throws Exception { store = Db.open(dir); }
    @AfterEach void close() throws Exception { store.close(); }

    private static DivineProfile generous(String domain, long wealth) {
        return Profiles.make("mecenas", DivineCategory.CONSTELLATION, domain, List.of(), Profiles.traits(Trait.GENEROSITY, 90), wealth);
    }

    @Test void plannerRespectsBudgetAndCatalog() {
        DivineProfile rich = generous("protección", 100_000);
        for (long seed = 0; seed < 60; seed++) {
            Optional<Reward> r = RewardPlanner.plan(rich, InterestLevel.HIGH_INTEREST, 8, 5000, 2000, new Random(seed));
            assertTrue(r.isPresent());
            assertTrue(r.get().costAc() >= 10 && r.get().costAc() <= 2000);
            if (r.get().kind() == Reward.Kind.ITEM) assertTrue(ItemCatalog.find(r.get().item()).isPresent());
        }
    }

    @Test void poorDivinitiesOnlySendSmallGifts() {
        DivineProfile poor = generous("exploración", 40);
        for (long seed = 0; seed < 60; seed++) {
            Optional<Reward> r = RewardPlanner.plan(poor, InterestLevel.FASCINATION, 9, 40, 2000, new Random(seed));
            assertTrue(r.isPresent());
            assertTrue(r.get().costAc() <= 20, "coste " + r.get().costAc());
        }
        assertTrue(RewardPlanner.plan(poor, InterestLevel.FASCINATION, 9, 15, 2000, new Random(1)).isEmpty());
    }

    @Test void importanceAndInterestScaleTheReward() {
        DivineProfile rich = generous("riqueza", 1_000_000);
        long minor = 0, major = 0;
        for (long seed = 0; seed < 40; seed++) {
            minor += RewardPlanner.plan(rich, InterestLevel.INTEREST, 3, 1_000_000, 10_000, new Random(seed)).orElseThrow().costAc();
            major += RewardPlanner.plan(rich, InterestLevel.FASCINATION, 9, 1_000_000, 10_000, new Random(seed)).orElseThrow().costAc();
        }
        assertTrue(major > minor);
    }

    @Test void rewardTextIsFormattedForTheScreen() {
        assertEquals("+100 AC", new Reward(Reward.Kind.AC, 100, null, 0, "100 AC", Icon.AC_COINS).bigText());
        assertEquals("+1.000 AC", new Reward(Reward.Kind.AC, 1000, null, 0, "1000 AC", Icon.AC_COINS).bigText());
        assertEquals("+10.000 AC", new Reward(Reward.Kind.AC, 10000, null, 0, "10000 AC", Icon.AC_COINS).bigText());
        assertEquals("Manzana dorada × 1", new Reward(Reward.Kind.ITEM, 150, "GOLDEN_APPLE", 1, "Manzana dorada", Icon.CONSUMABLE).bigText());
    }

    @Test void budgetRegeneratesAndNeverExceedsWealth() {
        assertEquals(200, BudgetService.computeAvailable(100, 0, 86_400_000L, 1000, 0.1));
        assertEquals(1000, BudgetService.computeAvailable(950, 0, 86_400_000L * 10, 1000, 0.1));
        assertEquals(0, BudgetService.computeAvailable(-5, 0, 0, 1000, 0.1));
    }

    @Test void budgetSpendingIsAtomicAndRefundable() throws Exception {
        DivineStateStore state = new DivineStateStore(store);
        BudgetService budget = new BudgetService(store, state, 0.1);
        DivineProfile p = generous("riqueza", 1000);
        assertEquals(1000, budget.available(p, 5000));
        assertTrue(budget.spend(p, 300, 5000));
        assertEquals(700, budget.available(p, 5000));
        assertFalse(budget.spend(p, 800, 5000));
        assertEquals(700, budget.available(p, 5000));
        budget.refund(p, 100, 5000);
        assertEquals(800, budget.available(p, 5000));
        assertThrows(IllegalArgumentException.class, () -> budget.spend(p, 0, 5000));
    }

    @Test void validatorAppliesConfigurableLimits() {
        SponsorshipValidator.Limits limits = new SponsorshipValidator.Limits(1000, 3, 5, 500);
        Reward ok = new Reward(Reward.Kind.AC, 100, null, 0, "100 AC", Icon.AC_COINS);
        assertTrue(SponsorshipValidator.denialReason(limits, new SponsorshipValidator.Counts(0, 0, 0), ok).isEmpty());
        assertTrue(SponsorshipValidator.denialReason(limits, new SponsorshipValidator.Counts(1, 0, 0), ok).isPresent());
        assertTrue(SponsorshipValidator.denialReason(limits, new SponsorshipValidator.Counts(0, 3, 0), ok).isPresent());
        assertTrue(SponsorshipValidator.denialReason(limits, new SponsorshipValidator.Counts(0, 0, 5), ok).isPresent());
        Reward huge = new Reward(Reward.Kind.AC, 501, null, 0, "501 AC", Icon.AC_COINS);
        assertTrue(SponsorshipValidator.denialReason(limits, new SponsorshipValidator.Counts(0, 0, 0), huge).isPresent());
    }

    @Test void aTransactionCanOnlyBeDeliveredOnce() throws Exception {
        TransactionLedger ledger = new TransactionLedger(store);
        Reward reward = new Reward(Reward.Kind.AC, 100, null, 0, "100 AC", Icon.AC_COINS);
        String id = ledger.create("mecenas", player, reward, false, "COMBAT", "prueba", 1000);
        assertTrue(ledger.claim(id));
        assertFalse(ledger.claim(id));
        ledger.markDelivered(id, 2000);
        assertEquals(TransactionLedger.DELIVERED, ledger.byId(id).orElseThrow().status());
        assertFalse(ledger.claim(id));
        assertTrue(ledger.pendingFor(player).isEmpty());
    }

    @Test void undeliveredGiftsStayPendingAndCanBeClaimedLater() throws Exception {
        TransactionLedger ledger = new TransactionLedger(store);
        Reward apple = new Reward(Reward.Kind.ITEM, 150, "GOLDEN_APPLE", 1, "Manzana dorada", Icon.CONSUMABLE);
        String id = ledger.create("mecenas", player, apple, true, "SURVIVAL", "prueba", 1000);
        assertTrue(ledger.claim(id));
        ledger.release(id, TransactionLedger.PENDING_INVENTORY);
        assertEquals(1, ledger.pendingFor(player).size());
        assertTrue(ledger.claim(id));
        ledger.markDelivered(id, 3000);
        assertTrue(ledger.pendingFor(player).isEmpty());
        assertEquals(1, ledger.countPair("mecenas", player, 0));
        assertEquals(1, ledger.countPlayer(player, 0));
        assertEquals(1, ledger.countEntity("mecenas", 0));
        assertEquals(0, ledger.countEntity("mecenas", 5000));
    }

    @Test void interruptedDeliveriesNeverDuplicateItems() throws Exception {
        TransactionLedger ledger = new TransactionLedger(store);
        String money = ledger.create("mecenas", player, new Reward(Reward.Kind.AC, 100, null, 0, "100 AC", Icon.AC_COINS), false, "COMBAT", "x", 1000);
        String item = ledger.create("mecenas", player, new Reward(Reward.Kind.ITEM, 150, "GOLDEN_APPLE", 1, "Manzana dorada", Icon.CONSUMABLE), false, "COMBAT", "x", 1001);
        ledger.claim(money);
        ledger.claim(item);
        assertEquals(2, ledger.recoverInterrupted());
        assertEquals(TransactionLedger.PENDING_ECONOMY, ledger.byId(money).orElseThrow().status());
        assertEquals(TransactionLedger.REVIEW, ledger.byId(item).orElseThrow().status());
        assertFalse(ledger.claim(item));
    }

    @Test void sponsorshipTypeFollowsTheEvent() {
        assertEquals(SponsorshipType.COMBAT, SponsorshipType.of(com.aetherium.divinidades.awareness.ObservationType.BOSS_DEFEATED, 6));
        assertEquals(SponsorshipType.SURVIVAL, SponsorshipType.of(com.aetherium.divinidades.awareness.ObservationType.SURVIVED_DANGER, 5));
        assertEquals(SponsorshipType.SPECIAL, SponsorshipType.of(com.aetherium.divinidades.awareness.ObservationType.FEAT, 9));
    }
}
