package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.awareness.DivineAwareness;
import com.aetherium.divinidades.awareness.ObservationListener;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.notice.NoticeService;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.Random;
import java.util.UUID;

/** Las divinidades pueden pedir favores por iniciativa propia cuando su interés por el jugador es suficiente. */
public final class FavorProposer implements ObservationListener {
    private static final long DAY = 86_400_000L;

    private final JavaPlugin plugin;
    private final FavorabilityService favorability;
    private final FavorService favors;
    private final NoticeService notices;
    private final Random random;

    public FavorProposer(JavaPlugin plugin, FavorabilityService favorability, FavorService favors,
                         NoticeService notices, Random random) {
        this.plugin = plugin;
        this.favorability = favorability;
        this.favors = favors;
        this.notices = notices;
        this.random = random;
    }

    @Override public void onObserved(Observed observed) {
        if (!plugin.getConfig().getBoolean("favors.autonomous", true)) return;
        if (observed.observation().detail().startsWith(DivineAwareness.CHAT_MARK)) return;
        DivineProfile profile = observed.profile();
        UUID player = observed.observation().playerId();
        long now = System.currentTimeMillis();
        try {
            if (!FavorService.worthAsking(profile, observed.level(), favorability.score(profile, player, now))) return;
            boolean levelUp = observed.level().ordinal() > observed.previous().ordinal();
            double chance = 6 + (levelUp ? 20 : 0)
                    + profile.trait(Trait.CONFIDENCE) * 0.15 + profile.trait(Trait.CURIOSITY) * 0.1;
            if (random.nextInt(100) >= chance) return;
            FavorPlan plan = FavorPlan.forProfile(profile);
            long days = Math.max(1, plugin.getConfig().getLong("favors.deadline-days", 7));
            FavorService.Favor favor = favors.ask(profile.id(), player, plan.kind(), plan.description(), now + days * DAY, now);
            notices.createFavorOffer(profile, player, favor, days, now);
        } catch (IllegalStateException alreadyAsked) {
            // Ya existe un favor abierto o se pidió uno recientemente.
        } catch (SQLException | RuntimeException ex) {
            plugin.getLogger().warning("Favor omitido: " + ex.getMessage());
        }
    }
}
