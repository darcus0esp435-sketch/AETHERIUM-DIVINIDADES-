package com.aetherium.divinidades.ai;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Motor de IA local asíncrono. Cola con prioridad y capacidad limitada, concurrencia controlada, caché con caducidad,
 * y reconexión automática con espera creciente. Nunca lanza excepciones a quien lo usa ni se ejecuta en el hilo del
 * servidor: cuando el motor no está disponible, el futuro termina vacío y quien llama usa su alternativa local.
 */
public final class AiEngine implements AutoCloseable {
    public record Config(int maxConcurrent, int queueCapacity, int maxPromptChars, int maxResponseChars,
                         int cacheEntries, long cacheTtlMillis, int failuresBeforeOffline,
                         long retryBackoffMillis, long maxBackoffMillis) {
        public static Config defaults() { return new Config(1, 32, 6000, 600, 128, 600_000L, 3, 15_000L, 300_000L); }
    }
    public record Stats(long submitted, long completed, long failed, long rejected, long cacheHits,
                        int queued, boolean online, boolean suspended, String provider,
                        double avgLatencyMillis, String lastError) {}

    private static final class Job implements Comparable<Job> {
        final InferenceRequest request;
        final CompletableFuture<Optional<String>> future = new CompletableFuture<>();
        final long seq;
        Job(InferenceRequest request, long seq) { this.request = request; this.seq = seq; }
        @Override public int compareTo(Job o) {
            int c = Integer.compare(request.priority(), o.request.priority());
            return c != 0 ? c : Long.compare(seq, o.seq);
        }
    }
    private record CacheEntry(String text, long expiresAt) {}

    private final Config config;
    private final PriorityBlockingQueue<Job> queue = new PriorityBlockingQueue<>();
    private final Map<String, CacheEntry> cache;
    private final AtomicLong sequence = new AtomicLong();
    private final AtomicLong submitted = new AtomicLong(), completed = new AtomicLong(), failed = new AtomicLong(),
            rejected = new AtomicLong(), cacheHits = new AtomicLong();
    private final ExecutorService workers;
    private final ScheduledExecutorService prober;
    private volatile InferenceProvider provider;
    private volatile boolean running = true;
    private volatile boolean suspended;
    private volatile boolean online = true;
    private volatile int consecutiveFailures;
    private volatile long nextRetryAt;
    private volatile long currentBackoff;
    private volatile double avgLatency;
    private volatile String lastError = "";

    public AiEngine(InferenceProvider provider, Config config) {
        this.provider = provider;
        this.config = config;
        this.currentBackoff = config.retryBackoffMillis();
        final int cap = Math.max(1, config.cacheEntries());
        this.cache = new LinkedHashMap<>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) { return size() > cap; }
        };
        int threads = Math.max(1, config.maxConcurrent());
        this.workers = Executors.newFixedThreadPool(threads, r -> daemon(r, "aetherium-ai-worker"));
        for (int i = 0; i < threads; i++) workers.execute(this::workerLoop);
        this.prober = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "aetherium-ai-probe"));
        this.prober.scheduleWithFixedDelay(this::probe, 20, 20, TimeUnit.SECONDS);
    }

    private static Thread daemon(Runnable r, String name) { Thread t = new Thread(r, name); t.setDaemon(true); return t; }

    /** Encola una solicitud. El futuro siempre termina; vacío significa "usa la alternativa local". */
    public CompletableFuture<Optional<String>> submit(InferenceRequest request) {
        submitted.incrementAndGet();
        if (!running || suspended || request.prompt().length() > config.maxPromptChars()) return reject();
        if (request.cacheable()) {
            String hit = cached(request.prompt());
            if (hit != null) { cacheHits.incrementAndGet(); return CompletableFuture.completedFuture(Optional.of(hit)); }
        }
        if (!online && System.currentTimeMillis() < nextRetryAt) return reject();
        if (queue.size() >= config.queueCapacity()) return reject();
        Job job = new Job(request, sequence.incrementAndGet());
        queue.add(job);
        return job.future;
    }

    private CompletableFuture<Optional<String>> reject() {
        rejected.incrementAndGet();
        return CompletableFuture.completedFuture(Optional.empty());
    }

    private void workerLoop() {
        while (running) {
            Job job;
            try { job = queue.poll(500, TimeUnit.MILLISECONDS); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); return; }
            if (job == null) continue;
            if (suspended || (!online && System.currentTimeMillis() < nextRetryAt)) {
                rejected.incrementAndGet();
                job.future.complete(Optional.empty());
                continue;
            }
            run(job);
        }
    }

    private void run(Job job) {
        long started = System.nanoTime();
        try {
            String raw = provider.generate(job.request);
            String text = raw == null ? "" : raw.strip();
            if (text.length() > config.maxResponseChars()) text = text.substring(0, config.maxResponseChars());
            double ms = (System.nanoTime() - started) / 1_000_000.0;
            avgLatency = avgLatency == 0 ? ms : avgLatency * 0.8 + ms * 0.2;
            markSuccess();
            completed.incrementAndGet();
            if (text.isEmpty()) { job.future.complete(Optional.empty()); return; }
            if (job.request.cacheable()) cachePut(job.request.prompt(), text);
            job.future.complete(Optional.of(text));
        } catch (IOException | RuntimeException ex) {
            markFailure(ex);
            job.future.complete(Optional.empty());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            job.future.complete(Optional.empty());
        }
    }

    private void markSuccess() {
        consecutiveFailures = 0;
        online = true;
        currentBackoff = config.retryBackoffMillis();
    }

    private void markFailure(Exception ex) {
        failed.incrementAndGet();
        lastError = ex.getClass().getSimpleName() + ": " + ex.getMessage();
        int failures = ++consecutiveFailures;
        if (failures >= config.failuresBeforeOffline()) {
            online = false;
            nextRetryAt = System.currentTimeMillis() + currentBackoff;
            currentBackoff = Math.min(config.maxBackoffMillis(), currentBackoff * 2);
        }
    }

    /** Si el motor está marcado como caído, comprueba periódicamente si ha vuelto (reconexión automática). */
    private void probe() {
        if (!running || online || System.currentTimeMillis() < nextRetryAt) return;
        try {
            if (provider.ping()) markSuccess();
            else nextRetryAt = System.currentTimeMillis() + currentBackoff;
        } catch (RuntimeException ex) {
            nextRetryAt = System.currentTimeMillis() + currentBackoff;
        }
    }

    private String cached(String prompt) {
        synchronized (cache) {
            CacheEntry e = cache.get(prompt);
            if (e == null) return null;
            if (e.expiresAt() < System.currentTimeMillis()) { cache.remove(prompt); return null; }
            return e.text();
        }
    }

    private void cachePut(String prompt, String text) {
        synchronized (cache) { cache.put(prompt, new CacheEntry(text, System.currentTimeMillis() + config.cacheTtlMillis())); }
    }

    public void setProvider(InferenceProvider next) {
        this.provider = next;
        synchronized (cache) { cache.clear(); }
        markSuccess();
    }

    public void setSuspended(boolean value) { this.suspended = value; }
    public boolean isOnline() { return online && !suspended; }

    public Stats stats() {
        return new Stats(submitted.get(), completed.get(), failed.get(), rejected.get(), cacheHits.get(), queue.size(),
                online, suspended, provider.name(), avgLatency, lastError);
    }

    @Override public void close() {
        running = false;
        prober.shutdownNow();
        workers.shutdownNow();
        Job job;
        while ((job = queue.poll()) != null) job.future.complete(Optional.empty());
    }
}
