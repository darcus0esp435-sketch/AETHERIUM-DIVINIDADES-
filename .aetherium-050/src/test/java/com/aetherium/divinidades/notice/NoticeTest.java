package com.aetherium.divinidades.notice;

import com.aetherium.divinidades.bonds.FavorKind;
import com.aetherium.divinidades.bonds.FavorabilityService;
import com.aetherium.divinidades.bonds.Pact;
import com.aetherium.divinidades.bonds.PactService;
import com.aetherium.divinidades.bonds.PactTerms;
import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.manifest.Icon;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.sponsorship.BudgetService;
import com.aetherium.divinidades.sponsorship.Reward;
import com.aetherium.divinidades.sponsorship.TransactionLedger;
import com.aetherium.divinidades.state.DivineStateStore;
import com.aetherium.divinidades.support.Db;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NoticeTest {
    @TempDir Path dir;
    DivineMemoryStore store;
    DivineIdentityRegistry registry;
    FavorabilityService favor;
    PactService pacts;
    TransactionLedger ledger;
    BudgetService budget;
    NoticeService notices;
    DivineProfile proud;
    final List<String> delivered = new ArrayList<>();
    final List<Notice> shown = new ArrayList<>();
    final UUID player = UUID.randomUUID();
    final String me = player.toString();

    @BeforeEach void open() throws Exception {
        store = Db.open(dir);
        proud = Profiles.make("orgullosa", DivineCategory.GODDESS, "guerra", List.of(), Profiles.traits(Trait.PRIDE, 90), 1000);
        registry = new DivineIdentityRegistry();
        registry.register(proud);
        registry.register(Profiles.make("amable", DivineCategory.GODDESS, "protección", List.of(), Profiles.traits(Trait.PRIDE, 10, Trait.EMPATHY, 90), 1000));
        favor = new FavorabilityService(store);
        pacts = new PactService(store, favor);
        ledger = new TransactionLedger(store);
        budget = new BudgetService(store, new DivineStateStore(store), 0.1);
        notices = new NoticeService(store, registry, ledger, pacts, favor, budget, 1000);
        notices.setDeliver(delivered::add);
        notices.setPresenter(shown::add);
    }
    @AfterEach void close() throws Exception { store.close(); }

    private String offeredGift(DivineProfile p, long cost, long now) throws Exception {
        assertTrue(budget.spend(p, cost, now));
        Reward reward = new Reward(Reward.Kind.AC, cost, null, 0, cost + " AC", Icon.AC_COINS);
        String tx = ledger.create(p.id(), player, reward, false, "COMBAT", "BOSS_DEFEATED: Dragón", now);
        notices.createGift(p, player, tx, reward, false, "BOSS_DEFEATED: Dragón", now);
        return tx;
    }

    @Test void aGiftIsOnlyDeliveredIfThePlayerAccepts() throws Exception {
        String tx = offeredGift(proud, 300, 1000);
        assertEquals(1, shown.size());
        Notice n = shown.get(0);
        assertEquals(Notice.Kind.GIFT, n.kind());
        assertEquals("Regalo divino", n.title());
        assertTrue(n.message().contains("300 AC"));
        assertTrue(n.message().contains("Vi cómo derrotaste a un enemigo poderoso."));
        assertEquals(TransactionLedger.OFFERED, ledger.byId(tx).orElseThrow().status());
        assertTrue(delivered.isEmpty(), "nada se entrega antes de aceptar");
        assertFalse(ledger.claim(tx), "una oferta no se puede reclamar sin aceptar");

        NoticeService.Result r = notices.resolve(n.id(), player, true, 1500);
        assertEquals(List.of(tx), delivered);
        assertTrue(r.messages().get(0).contains("aceptado"));
        assertThrows(IllegalStateException.class, () -> notices.resolve(n.id(), player, true, 1600));
        assertEquals(1, delivered.size());
        assertEquals(1, ledger.countPair("orgullosa", player, 0));
    }

    @Test void rejectingRefundsTheDivinityAndNeverDelivers() throws Exception {
        long before = budget.available(proud, 1000);
        String tx = offeredGift(proud, 300, 1000);
        assertEquals(before - 300, budget.available(proud, 1000));
        Notice n = shown.get(0);
        notices.resolve(n.id(), player, false, 1500);
        assertTrue(delivered.isEmpty());
        assertEquals(TransactionLedger.DECLINED, ledger.byId(tx).orElseThrow().status());
        assertEquals(before, budget.available(proud, 1500));
        assertEquals(0, ledger.countPair("orgullosa", player, 0), "un regalo rechazado no cuenta para los límites");
        assertEquals(1, favor.count("orgullosa", player, FavorKind.DISPLEASED), "una orgullosa se toma mal el desaire");
    }

    @Test void kindDivinitiesDoNotTakeARejectionPersonally() throws Exception {
        DivineProfile kind = registry.get("amable").orElseThrow();
        offeredGift(kind, 100, 1000);
        notices.resolve(shown.get(0).id(), player, false, 1500);
        assertEquals(0, favor.count("amable", player, FavorKind.DISPLEASED));
    }

    @Test void unansweredNoticesExpireAndGiftsAreRefunded() throws Exception {
        long before = budget.available(proud, 1000);
        String tx = offeredGift(proud, 200, 1000);
        assertEquals(1, notices.pending(player, 1500).size());
        assertEquals(0, notices.pending(player, 2500).size(), "caducado");
        assertEquals(1, notices.expireDue(2500));
        assertEquals(TransactionLedger.DECLINED, ledger.byId(tx).orElseThrow().status());
        assertEquals(before, budget.available(proud, 2500));
        assertEquals(0, favor.count("orgullosa", player, FavorKind.DISPLEASED), "caducar no tiene consecuencias");
        assertEquals(0, notices.expireDue(2600));
    }

    @Test void pactOfferIsAnsweredFromTheNotice() throws Exception {
        PactTerms terms = PactTerms.forProfile(proud, InterestLevel.HIGH_INTEREST);
        Pact pact = pacts.propose("orgullosa", PactService.PLAYER, me, terms.conditions(), terms.benefits(), terms.obligations(), terms.breach(), terms.durationMillis(), 1000);
        Notice n = notices.createPactOffer(proud, player, pact.id(), terms, 1000);
        assertEquals("Propuesta de servicio", n.title());
        assertTrue(n.message().contains("¿Quieres servirme?") || n.message().contains("servirme"));
        assertTrue(n.message().contains("Te pido:"));
        notices.resolve(n.id(), player, true, 2000);
        assertEquals(Pact.Status.ACTIVE, pacts.byId(pact.id()).orElseThrow().status());

        Pact other = pacts.propose("amable", PactService.PLAYER, me, "c", "b", "o", "x", 0, 3000);
        Notice m = notices.createPactOffer(registry.get("amable").orElseThrow(), player, other.id(), PactTerms.forProfile(registry.get("amable").orElseThrow(), InterestLevel.HIGH_INTEREST), 3000);
        notices.resolve(m.id(), player, false, 4000);
        assertEquals(Pact.Status.REJECTED, pacts.byId(other.id()).orElseThrow().status());
    }

    @Test void onlyTheAddresseeCanAnswer() throws Exception {
        offeredGift(proud, 100, 1000);
        assertThrows(IllegalArgumentException.class, () -> notices.resolve(shown.get(0).id(), UUID.randomUUID(), true, 1100));
        assertThrows(IllegalArgumentException.class, () -> notices.resolve("no-existe", player, true, 1100));
        assertTrue(delivered.isEmpty());
    }

    @Test void messagesSpeakInTheStyleOfEachDivinity() {
        Reward r = new Reward(Reward.Kind.ITEM, 150, "GOLDEN_APPLE", 1, "Manzana dorada", Icon.CONSUMABLE);
        String proudMsg = NoticeText.gift(proud, r, "FEAT: x");
        assertTrue(proudMsg.contains("reconozco tu valor"));
        DivineProfile gentle = Profiles.make("amable2", DivineCategory.GODDESS, "", List.of(), Profiles.traits(Trait.EMPATHY, 90), 0);
        assertTrue(NoticeText.gift(gentle, r, "FEAT: x").contains("Quiero ayudarte"));
        assertTrue(NoticeText.gift(gentle, r, null).contains("Manzana dorada"));
        assertEquals("100 AC", NoticeText.rewardPhrase(new Reward(Reward.Kind.AC, 100, null, 0, "100 AC", Icon.AC_COINS)));
        assertEquals("mi bendición (300 s)", NoticeText.rewardPhrase(new Reward(Reward.Kind.BLESSING, 0, "PROTECTION", 300, "x", Icon.BLESSING)));
    }
}
