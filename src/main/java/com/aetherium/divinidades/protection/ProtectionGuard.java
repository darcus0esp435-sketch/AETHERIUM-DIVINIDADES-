package com.aetherium.divinidades.protection;

import java.util.Objects;

/**
 * Reglas inmutables de Aevian. Cualquier acción propuesta por la IA o por un sistema autónomo pasa por aquí
 * antes de ejecutarse. Estas reglas no son configurables y la IA nunca puede modificarlas.
 */
public final class ProtectionGuard {
    public enum ActionKind {
        PERMANENT_DEATH, ERASE_ENTITY_MEMORY, ERASE_ENTITY_IDENTITY,
        MODIFY_PROTECTION_RULES, MODIFY_FUNDAMENTAL_RULES,
        DIVINE_FALL,
        GRANT_MONEY, GRANT_ITEM, GRANT_BENEFIT, APPLY_PENALTY,
        SPEAK, OBSERVE, VISIT_WORLD
    }
    public enum Decision { ALLOW, DENY, REQUIRES_SERVER_VALIDATION }

    public record ProposedAction(ActionKind kind, String entityId, String reason) {
        public ProposedAction { Objects.requireNonNull(kind, "kind"); }
    }
    public record Verdict(Decision decision, String reason) {
        public boolean allowed() { return decision == Decision.ALLOW; }
    }

    /** Toda derrota de una entidad protegida es una Caída Divina, nunca una muerte definitiva. */
    public static ActionKind defeatOutcome() { return ActionKind.DIVINE_FALL; }

    public Verdict evaluate(ProposedAction action) {
        Objects.requireNonNull(action, "action");
        switch (action.kind()) {
            case PERMANENT_DEATH:
                return new Verdict(Decision.DENY, "Aevian protege la esencia de todas las divinidades: no existe muerte definitiva.");
            case ERASE_ENTITY_MEMORY:
                return new Verdict(Decision.DENY, "La memoria de una divinidad no puede borrarse por iniciativa propia.");
            case ERASE_ENTITY_IDENTITY:
                return new Verdict(Decision.DENY, "La identidad de una divinidad no puede eliminarse.");
            case MODIFY_PROTECTION_RULES:
            case MODIFY_FUNDAMENTAL_RULES:
                return new Verdict(Decision.DENY, "Ninguna IA puede modificar las reglas fundamentales del universo.");
            case GRANT_MONEY:
            case GRANT_ITEM:
            case GRANT_BENEFIT:
            case APPLY_PENALTY:
                return new Verdict(Decision.REQUIRES_SERVER_VALIDATION,
                        "La IA solo propone: el servidor debe validar y ejecutar la entrega.");
            default:
                return new Verdict(Decision.ALLOW, "Acción permitida.");
        }
    }
}
