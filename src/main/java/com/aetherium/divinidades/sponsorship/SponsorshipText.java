package com.aetherium.divinidades.sponsorship;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.manifest.ManifestationComposer;
import com.aetherium.divinidades.manifest.Revelation;

/** Redacta el aviso de patrocinio. La entidad puede revelar su identidad o permanecer anónima. */
public final class SponsorshipText {
    private SponsorshipText() {}

    public static Revelation revelation(boolean anonymous, boolean allowNames, InterestLevel level) {
        if (anonymous) return Revelation.ANONYMOUS;
        if (allowNames && level.atLeast(InterestLevel.HIGH_INTEREST)) return Revelation.IDENTIFIED;
        return Revelation.PARTIAL;
    }

    public static String subtitle(DivineProfile p, Revelation revelation, Reward.Kind kind) {
        String subject = revelation == Revelation.ANONYMOUS ? "Un mecenas desconocido" : ManifestationComposer.subject(p, revelation);
        return switch (kind) {
            case AC -> subject + " ha decidido patrocinar tu aventura";
            case ITEM -> subject + " te ha enviado un regalo para ayudarte";
            case BLESSING -> subject + " ha concedido su bendición a tu aventura";
        };
    }
}
