package com.aetherium.divinidades.ai;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class AiEngineTest {
    static final class Fake implements InferenceProvider {
        final AtomicInteger calls = new AtomicInteger();
        volatile boolean fail;
        @Override public String name() { return "fake"; }
        @Override public String generate(InferenceRequest r) throws IOException {
            calls.incrementAndGet();
            if (fail) throw new IOException("caído");
            return "respuesta de prueba";
        }
        @Override public boolean ping() { return !fail; }
    }

    private AiEngine engine;

    @AfterEach void close() { if (engine != null) engine.close(); }

    private static InferenceRequest req(String prompt, boolean cacheable) { return new InferenceRequest(prompt, 50, 5, cacheable); }

    @Test void returnsGeneratedText() throws Exception {
        engine = new AiEngine(new Fake(), new AiEngine.Config(1, 4, 6000, 600, 16, 60_000, 2, 5000, 10_000));
        Optional<String> out = engine.submit(req("hola", false)).get(3, TimeUnit.SECONDS);
        assertEquals(Optional.of("respuesta de prueba"), out);
        assertEquals(1, engine.stats().completed());
    }

    @Test void cacheAvoidsRepeatedCalls() throws Exception {
        Fake fake = new Fake();
        engine = new AiEngine(fake, new AiEngine.Config(1, 4, 6000, 600, 16, 60_000, 2, 5000, 10_000));
        engine.submit(req("misma pregunta", true)).get(3, TimeUnit.SECONDS);
        engine.submit(req("misma pregunta", true)).get(3, TimeUnit.SECONDS);
        assertEquals(1, fake.calls.get());
        assertEquals(1, engine.stats().cacheHits());
    }

    @Test void goesOfflineAfterRepeatedFailuresAndStopsCallingTheProvider() throws Exception {
        Fake fake = new Fake();
        fake.fail = true;
        engine = new AiEngine(fake, new AiEngine.Config(1, 4, 6000, 600, 16, 60_000, 2, 5000, 10_000));
        assertTrue(engine.submit(req("uno", false)).get(3, TimeUnit.SECONDS).isEmpty());
        assertTrue(engine.submit(req("dos", false)).get(3, TimeUnit.SECONDS).isEmpty());
        assertFalse(engine.isOnline());
        assertTrue(engine.submit(req("tres", false)).get(3, TimeUnit.SECONDS).isEmpty());
        assertEquals(2, fake.calls.get());
    }

    @Test void reconnectsAutomaticallyWhenTheEngineReturns() throws Exception {
        Fake fake = new Fake();
        fake.fail = true;
        engine = new AiEngine(fake, new AiEngine.Config(1, 4, 6000, 600, 16, 60_000, 1, 50, 200));
        assertTrue(engine.submit(req("cae", false)).get(3, TimeUnit.SECONDS).isEmpty());
        assertFalse(engine.isOnline());
        fake.fail = false;
        Thread.sleep(200);
        assertTrue(engine.submit(req("vuelve", false)).get(3, TimeUnit.SECONDS).isPresent());
        assertTrue(engine.isOnline());
    }

    @Test void suspendedAndOversizedRequestsFallBackToLocalLogic() throws Exception {
        Fake fake = new Fake();
        engine = new AiEngine(fake, new AiEngine.Config(1, 4, 20, 600, 16, 60_000, 2, 5000, 10_000));
        assertTrue(engine.submit(req("x".repeat(100), false)).get(3, TimeUnit.SECONDS).isEmpty());
        engine.setSuspended(true);
        assertTrue(engine.submit(req("corto", false)).get(3, TimeUnit.SECONDS).isEmpty());
        assertEquals(0, fake.calls.get());
    }

    @Test void holderWithoutEngineAlwaysReturnsEmpty() throws Exception {
        AiHolder holder = new AiHolder(null);
        assertTrue(holder.submit(req("hola", false)).get(1, TimeUnit.SECONDS).isEmpty());
        assertFalse(holder.isOnline());
    }
}
