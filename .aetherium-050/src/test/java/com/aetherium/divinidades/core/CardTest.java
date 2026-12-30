package com.aetherium.divinidades.core;

import com.aetherium.divinidades.bonds.FavorKind;
import com.aetherium.divinidades.bonds.FavorabilityService;
import com.aetherium.divinidades.bonds.Pact;
import com.aetherium.divinidades.bonds.PactService;
import com.aetherium.divinidades.core.card.CardAction;
import com.aetherium.divinidades.core.card.CardInventory;
import com.aetherium.divinidades.core.card.CardView;
import com.aetherium.divinidades.core.card.DivineCardService;
import com.aetherium.divinidades.identity.CardInfo;
import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.memory.DivineMemoryStore;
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
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CardTest {
    private static final long DAY = 86_400_000L;
    @TempDir Path dir;
    DivineMemoryStore store;
    DivineStateStore state;
    DivineIdentityRegistry registry;
    FavorabilityService favor;
    PactService pacts;
    TransactionLedger ledger;
    DivineCardService service;
    final List<String> delivered = new ArrayList<>();
    final UUID player = UUID.randomUUID();
    final String me = player.toString();

    @BeforeEach void open() throws Exception {
        store = Db.open(dir);
        state = new DivineStateStore(store);
        registry = new DivineIdentityRegistry();
        registry.register(Profiles.make("khanae", DivineCategory.CONSTELLATION, "vida", List.of("sanación"),
                Profiles.traits(Trait.GENEROSITY, 100, Trait.EMPATHY, 100), 5000),
                new CardInfo("de la Vida", "Tras la hambruna enseñó a guardar semilla antes de repartir el grano.", "khanae"));
        favor = new FavorabilityService(store);
        pacts = new PactService(store, favor);
        ledger = new TransactionLedger(store);
        service = new DivineCardService(store, state, registry, pacts, favor, ledger, delivered::add, new Random(1),
                DivineCardService.Settings.defaults());
    }
    @AfterEach void close() throws Exception { store.close(); }

    private Pact activePact() throws Exception {
        Pact p = pacts.propose("khanae", PactService.PLAYER, me, "Un pacto de vida", "Mi bendición", "Ayudar a otros", "Retiraré mi favor", 0, 1000);
        return pacts.respond(p.id(), me, true, 2000);
    }

    @Test void aPlayerOnlyKnowsWhatHasBeenRevealed() throws Exception {
        assertFalse(service.isKnown(player, "khanae"));
        assertTrue(service.knownBy(player).isEmpty());
        service.markKnown("khanae", player, 1);
        assertTrue(service.isKnown(player, "khanae"));
        assertFalse(service.isKnown(UUID.randomUUID(), "khanae"));
        assertEquals(1, service.knownBy(player).size());
    }

    @Test void havingAPactMakesTheEntityKnown() throws Exception {
        pacts.propose("khanae", PactService.PLAYER, me, "c", "b", "o", "x", 0, 1000);
        assertTrue(service.isKnown(player, "khanae"));
    }

    @Test void freshCardShowsLockedPatronageAndDisabledButtons() throws Exception {
        CardView v = service.view(player, "khanae", 5000);
        assertEquals("Khanae, Constelación de la Vida", v.heading());
        assertEquals("Vida", v.domainLine());
        assertEquals(List.of("Patrocinio por desbloquear", "Sello: requiere patrocinio", "Enfriamiento: ninguno"), v.statusLines());
        assertEquals("khanae", v.portraitKey());
        assertTrue(v.enabled(CardAction.CLOSE));
        for (CardAction a : List.of(CardAction.CONTRACT, CardAction.ACCEPT, CardAction.RENEW, CardAction.REJECT,
                CardAction.CANCEL, CardAction.SEAL, CardAction.STIGMA)) assertFalse(v.enabled(a), a.name());
    }

    @Test void pendingProposalCanBeAcceptedFromTheCard() throws Exception {
        pacts.propose("khanae", PactService.PLAYER, me, "c", "b", "o", "x", 0, 1000);
        CardView v = service.view(player, "khanae", 5000);
        assertEquals("Patrocinio: propuesta pendiente", v.statusLines().get(0));
        assertTrue(v.enabled(CardAction.ACCEPT));
        assertTrue(v.enabled(CardAction.REJECT));
        assertTrue(v.enabled(CardAction.CONTRACT));
        assertFalse(v.enabled(CardAction.SEAL));
        service.execute(player, "Marta", "khanae", CardAction.ACCEPT, 6000);
        CardView after = service.view(player, "khanae", 6000);
        assertEquals("Patrocinio activo", after.statusLines().get(0));
        assertTrue(after.enabled(CardAction.CANCEL));
        assertFalse(after.enabled(CardAction.ACCEPT));
    }

    @Test void rejectingLeavesNoObligation() throws Exception {
        pacts.propose("khanae", PactService.PLAYER, me, "c", "b", "o", "x", 0, 1000);
        service.execute(player, "Marta", "khanae", CardAction.REJECT, 2000);
        assertEquals("Patrocinio por desbloquear", service.view(player, "khanae", 3000).statusLines().get(0));
        assertEquals(0, favor.count("khanae", player, FavorKind.PACT_BROKEN));
    }

    @Test void sealAndStigmaGoThroughTheLedgerOnceAndStartACooldown() throws Exception {
        activePact();
        CardView v = service.view(player, "khanae", 10_000);
        assertTrue(v.enabled(CardAction.SEAL));
        assertTrue(v.enabled(CardAction.STIGMA));

        service.execute(player, "Marta", "khanae", CardAction.SEAL, 10_000);
        assertEquals(1, delivered.size());
        TransactionLedger.Tx seal = ledger.byId(delivered.get(0)).orElseThrow();
        assertEquals("SEAL", seal.item());
        assertEquals("Sello de Khanae", seal.displayName());
        assertEquals(0, seal.costAc());

        CardView cooling = service.view(player, "khanae", 10_000 + DAY);
        assertEquals("Sello: en enfriamiento", cooling.statusLines().get(1));
        assertEquals("Enfriamiento: 6 d 0 h", cooling.statusLines().get(2));
        assertFalse(cooling.enabled(CardAction.SEAL));
        ActionResultCheck.assertNotRepeated(service, player, "khanae", CardAction.SEAL, 10_000 + DAY, delivered);

        service.execute(player, "Marta", "khanae", CardAction.STIGMA, 11_000);
        TransactionLedger.Tx stigma = ledger.byId(delivered.get(1)).orElseThrow();
        assertEquals("BLESSING", stigma.kind().name());
        assertEquals("PROTECTION", stigma.item());
        assertEquals(300, stigma.amount());
        assertTrue(service.view(player, "khanae", 10_000 + 8 * DAY).enabled(CardAction.SEAL));
    }

    @Test void cancellingAnActivePactIsRememberedByTheDivinity() throws Exception {
        Pact p = activePact();
        service.execute(player, "Marta", "khanae", CardAction.CANCEL, 5000);
        assertEquals(Pact.Status.CANCELLED, pacts.byId(p.id()).orElseThrow().status());
        assertEquals(1, favor.count("khanae", player, FavorKind.DISPLEASED));
        assertTrue(store.recent("khanae", 10).stream().anyMatch(e -> e.summary().contains("canceló")));
    }

    @Test void renewalIsDecidedByTheDivinity() throws Exception {
        Pact p = activePact();
        DivineCardService.ActionResult result = service.execute(player, "Marta", "khanae", CardAction.RENEW, 5000);
        // Khanae es generosa y empática: acepta y propone la renovación, que el jugador confirma con Aceptar.
        assertTrue(result.messages().get(0).contains("propone renovar"));
        CardView v = service.view(player, "khanae", 5000);
        assertTrue(v.enabled(CardAction.ACCEPT));
        service.execute(player, "Marta", "khanae", CardAction.ACCEPT, 6000);
        assertEquals(Pact.Status.COMPLETED, pacts.byId(p.id()).orElseThrow().status());
    }

    @Test void contractShowsTheTerms() throws Exception {
        activePact();
        DivineCardService.ActionResult r = service.execute(player, "Marta", "khanae", CardAction.CONTRACT, 5000);
        String all = String.join("\n", r.messages());
        assertTrue(all.contains("Un pacto de vida"));
        assertTrue(all.contains("Mi bendición"));
        assertTrue(all.contains("Ayudar a otros"));
        assertTrue(all.contains("permanente"));
    }

    @Test void unavailableActionsDoNothing() throws Exception {
        DivineCardService.ActionResult r = service.execute(player, "Marta", "khanae", CardAction.SEAL, 5000);
        assertTrue(r.messages().get(0).contains("Requiere patrocinio"));
        assertTrue(delivered.isEmpty());
        assertTrue(service.execute(player, "Marta", "khanae", CardAction.CLOSE, 5000).close());
        assertThrows(IllegalArgumentException.class, () -> service.view(player, "no_existe", 1));
    }

    @Test void interfaceGeometryAndGlyphsMatchThePack() {
        assertEquals(0xE200 + Math.floorMod("khanae".hashCode(), 0x1000), (int) CardInventory.portraitGlyph("khanae"));
        // Valores calculados con tools/make_card_assets.py: ambos lados deben usar el mismo glifo.
        assertEquals(0xE9EE, (int) CardInventory.portraitGlyph("khanae"));
        assertEquals(0xE8A0, (int) CardInventory.portraitGlyph("aelyra"));
    }

    @Test void textHelpers() {
        assertEquals("6 d 0 h", DivineCardService.formatDuration(6 * DAY));
        assertEquals("3 h 5 min", DivineCardService.formatDuration(3 * 3_600_000L + 5 * 60_000L));
        assertEquals("1 min", DivineCardService.formatDuration(10));
        assertEquals(List.of("uno dos", "tres"), DivineCardService.wrap("uno dos tres", 8));
        assertEquals("Constelación", DivineCardService.categoryLabel(DivineCategory.CONSTELLATION));
        assertEquals(CardInfo.EMPTY, CardInfo.fromMap(null));
        CardInfo info = CardInfo.fromMap(Map.of("epithet", "de la Vida", "lore", "texto", "portrait", "Khanae"));
        assertEquals("khanae", info.portrait());
        assertThrows(IllegalArgumentException.class, () -> new CardInfo("", "", "mal id"));
    }

    /** Ayuda para comprobar que un botón en enfriamiento no vuelve a entregar nada. */
    static final class ActionResultCheck {
        static void assertNotRepeated(DivineCardService s, UUID player, String entity, CardAction a, long now, List<String> delivered) throws Exception {
            int before = delivered.size();
            s.execute(player, "Marta", entity, a, now);
            assertEquals(before, delivered.size());
        }
    }
}
