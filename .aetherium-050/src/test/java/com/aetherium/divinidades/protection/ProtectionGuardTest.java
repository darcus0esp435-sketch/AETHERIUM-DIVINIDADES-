package com.aetherium.divinidades.protection;

import com.aetherium.divinidades.protection.ProtectionGuard.ActionKind;
import com.aetherium.divinidades.protection.ProtectionGuard.Decision;
import com.aetherium.divinidades.protection.ProtectionGuard.ProposedAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProtectionGuardTest {
    private final ProtectionGuard guard = new ProtectionGuard();

    private Decision decide(ActionKind kind) {
        return guard.evaluate(new ProposedAction(kind, "entidad_x", "prueba")).decision();
    }

    @Test void permanentDeathIsAlwaysDenied() {
        assertEquals(Decision.DENY, decide(ActionKind.PERMANENT_DEATH));
    }

    @Test void memoryAndIdentityCannotBeErased() {
        assertEquals(Decision.DENY, decide(ActionKind.ERASE_ENTITY_MEMORY));
        assertEquals(Decision.DENY, decide(ActionKind.ERASE_ENTITY_IDENTITY));
    }

    @Test void aiCannotChangeFundamentalRules() {
        assertEquals(Decision.DENY, decide(ActionKind.MODIFY_PROTECTION_RULES));
        assertEquals(Decision.DENY, decide(ActionKind.MODIFY_FUNDAMENTAL_RULES));
    }

    @Test void grantsAreOnlyProposalsThatNeedServerValidation() {
        for (ActionKind kind : new ActionKind[]{ActionKind.GRANT_MONEY, ActionKind.GRANT_ITEM,
                ActionKind.GRANT_BENEFIT, ActionKind.APPLY_PENALTY}) {
            assertEquals(Decision.REQUIRES_SERVER_VALIDATION, decide(kind));
            assertFalse(guard.evaluate(new ProposedAction(kind, "x", "y")).allowed());
        }
    }

    @Test void ordinaryActionsAreAllowed() {
        assertTrue(guard.evaluate(new ProposedAction(ActionKind.SPEAK, "x", "y")).allowed());
        assertTrue(guard.evaluate(new ProposedAction(ActionKind.OBSERVE, "x", "y")).allowed());
    }

    @Test void everyDefeatIsADivineFall() {
        assertEquals(ActionKind.DIVINE_FALL, ProtectionGuard.defeatOutcome());
    }
}
