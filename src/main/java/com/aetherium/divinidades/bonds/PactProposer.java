package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.awareness.InterestLevel;
import com.aetherium.divinidades.awareness.ObservationListener;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.notice.NoticeService;
import com.aetherium.divinidades.state.DivineStateStore;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.Random;
import java.util.UUID;

/** Una divinidad muy interesada en un jugador puede decidir, por sí misma, ofrecerle un pacto. Nunca es obligatorio. */
public final class PactProposer implements ObservationListener {
    private static final long WEEK = 7 * 86_400_000L;

    private final JavaPlugin plugin;
    private final DivineMemoryStore db;
    private final DivineStateStore state;
    private final PactService pacts;
    private final FavorabilityService favorability;
    private final NoticeService notices;
    private final Random random;

    public PactProposer(JavaPlugin plugin, DivineMemoryStore db, DivineStateStore state, PactService pacts,
                        FavorabilityService favorability, NoticeService notices, Random random) {
        this.plugin = plugin; this.db = db; this.state = state; this.pacts = pacts;
        this.favorability = favorability; this.notices = notices; this.random = random;
    }

    @Override public void onObserved(Observed o) {
        if (!plugin.getConfig().getBoolean("pacts.autonomous-proposals", true)) return;
        if (!o.level().atLeast(InterestLevel.HIGH_INTEREST)) return;
        DivineProfile p = o.profile();
        UUID player = o.observation().playerId();
        boolean levelUp = o.level().ordinal() > o.previous().ordinal();
        double chance = (levelUp ? 25 : 5) + p.trait(Trait.CONFIDENCE) * 0.3 + p.trait(Trait.CURIOSITY) * 0.2 + p.trait(Trait.GENEROSITY) * 0.1;
        if (random.nextInt(100) >= chance) return;
        long now = System.currentTimeMillis();
        try {
            if (now - state.getLong(p.id(), "pact-proposed." + player, 0) < WEEK) return;
            if (favorability.score(p, player, now) <= -20) return;
            PactTerms terms = PactTerms.forProfile(p, o.level());
            Pact pact = pacts.propose(p.id(), PactService.PLAYER, player.toString(), terms.conditions(), terms.benefits(),
                    terms.obligations(), terms.breach(), terms.durationMillis(), now);
            state.putLong(p.id(), "pact-proposed." + player, now, now);
            db.addEpisode(p.id(), player.toString(), "PACT", "Decidí ofrecer un pacto a " + o.observation().playerName(), 7, now, null);
            // La divinidad se presenta al jugador en una ventana con su retrato y su mensaje: aceptar o rechazar.
            notices.createPactOffer(p, player, pact.id(), terms, now);
            plugin.getLogger().info("Pacto propuesto: " + pact.id() + " de " + p.id() + " a " + player);
        } catch (SQLException | RuntimeException ex) {
            // Un pacto abierto previo o un límite alcanzado no son errores: simplemente no se propone otro.
            plugin.getLogger().fine("Propuesta de pacto omitida: " + ex.getMessage());
        }
    }
}
