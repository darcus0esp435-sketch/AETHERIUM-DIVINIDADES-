package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.support.Db;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PactServiceTest {
    @TempDir Path dir;
    DivineMemoryStore store;
    FavorabilityService favor;
    PactService pacts;
    UUID player = UUID.randomUUID();
    String me = player.toString();

    @BeforeEach void open() throws Exception {
        store = Db.open(dir);
        favor = new FavorabilityService(store);
        pacts = new PactService(store, favor);
    }
    @AfterEach void close() throws Exception { store.close(); }

    private Pact propose(long duration, long now) throws Exception {
        return pacts.propose("aelyra", PactService.PLAYER, me, "condiciones", "beneficios", "obligaciones", "consecuencias", duration, now);
    }

    @Test void proposedPactCanBeAcceptedAndCompletedAndIsRemembered() throws Exception {
        List<String> events = new ArrayList<>();
        pacts.addListener(e -> events.add(e.type()));
        Pact p = propose(0, 1000);
        assertEquals(Pact.Status.PROPOSED, p.status());
        assertThrows(IllegalStateException.class, () -> propose(0, 1100));
        assertThrows(IllegalArgumentException.class, () -> pacts.respond(p.id(), UUID.randomUUID().toString(), true, 1200));

        Pact active = pacts.respond(p.id(), me, true, 2000);
        assertEquals(Pact.Status.ACTIVE, active.status());
        assertTrue(active.permanent());
        assertEquals(0, active.expiresAt());

        Pact done = pacts.complete(p.id(), 3000);
        assertEquals(Pact.Status.COMPLETED, done.status());
        assertEquals(1, favor.count("aelyra", player, FavorKind.PACT_KEPT));
        assertEquals(List.of("ACTIVATED", "COMPLETED"), events);
        assertTrue(pacts.history(p.id()).size() >= 3);
        assertThrows(IllegalStateException.class, () -> pacts.complete(p.id(), 4000));
    }

    @Test void betrayalIsRememberedAndHurtsFavorability() throws Exception {
        Pact p = propose(0, 1000);
        pacts.respond(p.id(), me, true, 2000);
        Pact broken = pacts.breach(p.id(), "huyó", 3000);
        assertEquals(Pact.Status.BROKEN, broken.status());
        assertEquals(1, favor.count("aelyra", player, FavorKind.PACT_BROKEN));
        assertTrue(store.important("aelyra", 9, 5).stream().anyMatch(e -> e.kind().equals("PACT")));
        assertThrows(IllegalStateException.class, () -> pacts.breach(p.id(), "otra vez", 4000));
    }

    @Test void rejectionLeavesNoObligations() throws Exception {
        Pact p = propose(0, 1000);
        assertEquals(Pact.Status.REJECTED, pacts.respond(p.id(), me, false, 2000).status());
        assertThrows(IllegalStateException.class, () -> pacts.respond(p.id(), me, true, 3000));
        assertEquals(0, favor.count("aelyra", player, FavorKind.PACT_BROKEN));
    }

    @Test void counterOfferIsNegotiatedAndDecidedByTheDivinity() throws Exception {
        Pact p = propose(0, 1000);
        Pact countered = pacts.counter(p.id(), me, "condiciones", "beneficios", "menos obligaciones", "consecuencias", 1500);
        assertEquals(Pact.Status.NEGOTIATING, countered.status());
        assertEquals(2, countered.revision());
        assertEquals("menos obligaciones", countered.obligations());
        assertEquals(Pact.Status.ACTIVE, pacts.decideCounter(p.id(), true, 2000).status());

        Pact q = pacts.propose("otra", PactService.PLAYER, me, "c", "b", "o", "x", 0, 3000);
        pacts.counter(q.id(), me, "c", "b", "otra", "x", 3100);
        assertEquals(Pact.Status.REJECTED, pacts.decideCounter(q.id(), false, 3200).status());
    }

    @Test void temporaryPactsExpire() throws Exception {
        Pact p = propose(1000, 1000);
        Pact active = pacts.respond(p.id(), me, true, 2000);
        assertEquals(3000, active.expiresAt());
        assertEquals(0, pacts.expireDue(2500));
        assertEquals(1, pacts.expireDue(3500));
        assertEquals(Pact.Status.EXPIRED, pacts.byId(p.id()).orElseThrow().status());
    }

    @Test void renewalReplacesTheOldPactWhenAccepted() throws Exception {
        Pact p = propose(0, 1000);
        pacts.respond(p.id(), me, true, 2000);
        Pact renewal = pacts.renew(p.id(), 5000, 3000);
        assertEquals(Pact.Status.PROPOSED, renewal.status());
        assertEquals(p.id(), renewal.renewsId());
        pacts.respond(renewal.id(), me, true, 4000);
        assertEquals(Pact.Status.COMPLETED, pacts.byId(p.id()).orElseThrow().status());
        assertEquals(Pact.Status.ACTIVE, pacts.byId(renewal.id()).orElseThrow().status());
    }

    @Test void invalidProposalsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> pacts.propose("aelyra", "ROBOT", me, "c", "b", "o", "x", 0, 1));
        assertThrows(IllegalArgumentException.class, () -> pacts.propose("aelyra", PactService.PLAYER, me, " ", "b", "o", "x", 0, 1));
        assertThrows(IllegalArgumentException.class, () -> pacts.propose("aelyra", PactService.DIVINITY, "aelyra", "c", "b", "o", "x", 0, 1));
    }
}
