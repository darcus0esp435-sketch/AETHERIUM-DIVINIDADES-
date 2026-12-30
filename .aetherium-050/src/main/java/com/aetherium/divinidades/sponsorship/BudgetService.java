package com.aetherium.divinidades.sponsorship;

import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.state.DivineStateStore;

import java.sql.SQLException;

/**
 * Presupuesto propio de cada divinidad para patrocinar. Parte de su riqueza, se gasta con cada patrocinio y se
 * recupera poco a poco. Una entidad generosa puede gastar mucho, una pobre solo regalos pequeños y una poderosa puede
 * reservar sus grandes recompensas. El gasto es atómico: dos patrocinios simultáneos no pueden gastar el mismo dinero.
 */
public final class BudgetService {
    private final DivineMemoryStore db;
    private final DivineStateStore state;
    private final double regenFractionPerDay;

    public BudgetService(DivineMemoryStore db, DivineStateStore state, double regenFractionPerDay) {
        this.db = db;
        this.state = state;
        this.regenFractionPerDay = regenFractionPerDay;
    }

    /** Presupuesto disponible: valor guardado más la recuperación diaria, sin superar la riqueza de la divinidad. */
    public static long computeAvailable(long stored, long storedAt, long now, long wealth, double regenFractionPerDay) {
        double days = Math.max(0, now - storedAt) / 86_400_000.0;
        long regen = Math.round(wealth * regenFractionPerDay * days);
        return Math.max(0, Math.min(wealth, stored + regen));
    }

    public long available(DivineProfile p, long now) throws SQLException {
        long stored = state.getLong(p.id(), "budget.ac", p.wealthAc());
        long at = state.getLong(p.id(), "budget.at", now);
        return computeAvailable(stored, at, now, p.wealthAc(), regenFractionPerDay);
    }

    /** Descuenta amount si hay fondos. Devuelve false (sin cambios) si no alcanza. */
    public boolean spend(DivineProfile p, long amount, long now) throws SQLException {
        if (amount <= 0) throw new IllegalArgumentException("El gasto debe ser positivo.");
        return db.transaction(() -> {
            long available = available(p, now);
            if (available < amount) return false;
            state.putLong(p.id(), "budget.ac", available - amount, now);
            state.putLong(p.id(), "budget.at", now, now);
            return true;
        });
    }

    /** Devuelve fondos cuando una entrega falla definitivamente. */
    public void refund(DivineProfile p, long amount, long now) throws SQLException {
        db.transaction(() -> {
            long available = available(p, now);
            state.putLong(p.id(), "budget.ac", Math.min(p.wealthAc(), available + amount), now);
            state.putLong(p.id(), "budget.at", now, now);
            return null;
        });
    }
}
