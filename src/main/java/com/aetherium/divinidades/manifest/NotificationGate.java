package com.aetherium.divinidades.manifest;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Control anti-spam: intervalo mínimo entre manifestaciones y máximo por hora para cada jugador. */
public final class NotificationGate {
    private final long minIntervalMillis;
    private final int maxPerHour;
    private final Map<UUID, ArrayDeque<Long>> history = new HashMap<>();

    public NotificationGate(long minIntervalMillis, int maxPerHour) {
        this.minIntervalMillis = minIntervalMillis;
        this.maxPerHour = maxPerHour;
    }

    /** Si procede mostrar una notificación ahora, la registra y devuelve true. */
    public synchronized boolean tryAcquire(UUID player, long now) {
        ArrayDeque<Long> times = history.computeIfAbsent(player, k -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() > 3_600_000L) times.pollFirst();
        if (!times.isEmpty() && now - times.peekLast() < minIntervalMillis) return false;
        if (times.size() >= maxPerHour) return false;
        times.addLast(now);
        return true;
    }
}
