package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Favorabilidad contextual de -100 a 100. No es una barra que sube al repetir una acción: cada tipo de hecho tiene
 * rendimientos decrecientes, los hechos se desvanecen con el tiempo (los agravios mucho más despacio) y cada
 * divinidad pondera los hechos según su personalidad.
 */
public final class FavorabilityCalculator {
    private FavorabilityCalculator() {}

    public record FavorEvent(FavorKind kind, double weight, long at) {}

    public static int score(DivineProfile p, List<FavorEvent> events, long now) {
        Map<FavorKind, Double> sums = new EnumMap<>(FavorKind.class);
        for (FavorEvent e : events) {
            double ageDays = Math.max(0, now - e.at()) / 86_400_000.0;
            double decay = Math.pow(0.5, ageDays / e.kind().halfLifeDays());
            sums.merge(e.kind(), e.weight() * decay, Double::sum);
        }
        double total = 0;
        for (Map.Entry<FavorKind, Double> entry : sums.entrySet()) {
            FavorKind kind = entry.getKey();
            total += kind.sign() * kind.baseWeight() * 1.5 * Math.log(1 + entry.getValue()) * factor(p, kind);
        }
        return (int) Math.max(-100, Math.min(100, Math.round(total)));
    }

    /** Cuánto pesa cada tipo de hecho para esta divinidad (aprox. 0,6 a 1,6). */
    static double factor(DivineProfile p, FavorKind kind) {
        double f = switch (kind) {
            case OFFERING -> 0.7 + p.trait(Trait.PRIDE) / 200.0;
            case GIFT_RECEIVED -> 0.7 + (100 - p.trait(Trait.PRIDE)) / 250.0;
            case HELP, FAVOR_DONE -> 0.7 + p.trait(Trait.EMPATHY) / 150.0;
            case PACT_BROKEN, DISPLEASED -> 0.8 + p.trait(Trait.PRIDE) / 150.0 + p.trait(Trait.TEMPER) / 300.0;
            case PACT_KEPT -> 0.8 + p.trait(Trait.CONFIDENCE) / 250.0;
            case CONVERSATION -> 0.6 + p.trait(Trait.CURIOSITY) / 150.0;
            default -> 1.0;
        };
        return Math.max(0.6, Math.min(1.6, f));
    }
}
