package com.aetherium.divinidades.bonds;

import com.aetherium.divinidades.awareness.InterestTracker;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.memory.DivineMemoryStore;

import java.sql.SQLException;
import java.util.UUID;

/** Registra las ofrendas de los jugadores y su efecto en la favorabilidad, el interés y la memoria de la divinidad. */
public final class OfferingService {
    private final DivineMemoryStore db;
    private final FavorabilityService favorability;
    private final InterestTracker interest;

    public OfferingService(DivineMemoryStore db, FavorabilityService favorability, InterestTracker interest) throws SQLException {
        this.db = db;
        this.favorability = favorability;
        this.interest = interest;
        db.update("CREATE TABLE IF NOT EXISTS offerings(id INTEGER PRIMARY KEY AUTOINCREMENT, entity_id TEXT NOT NULL, player_id TEXT NOT NULL, "
                + "item TEXT NOT NULL, amount INTEGER NOT NULL, reaction TEXT NOT NULL, created_at INTEGER NOT NULL)");
    }

    public OfferingEvaluator.Result offer(DivineProfile profile, UUID player, String playerName, String itemKey, int amount, long now) throws SQLException {
        OfferingEvaluator.Result result = OfferingEvaluator.evaluate(profile, itemKey, amount);
        db.transaction(() -> {
            db.update("INSERT INTO offerings(entity_id, player_id, item, amount, reaction, created_at) VALUES(?,?,?,?,?,?)",
                    profile.id(), player.toString(), itemKey, amount, result.reaction().name(), now);
            favorability.record(profile.id(), player, FavorKind.OFFERING, result.favorWeight(), itemKey + " x" + amount, now);
            if (result.reaction() == OfferingEvaluator.Reaction.DISLIKED)
                favorability.record(profile.id(), player, FavorKind.DISPLEASED, 0.3, "Ofrenda poco apreciada", now);
            return null;
        });
        if (result.reaction() == OfferingEvaluator.Reaction.LIKED) interest.add(profile.id(), player, 6, now);
        else if (result.reaction() == OfferingEvaluator.Reaction.NEUTRAL) interest.add(profile.id(), player, 1, now);
        db.addEpisode(profile.id(), player.toString(), "OFFERING",
                playerName + " me ofrendó " + amount + " x " + itemKey + " (" + result.summary() + ")",
                result.reaction() == OfferingEvaluator.Reaction.LIKED ? 6 : 3, now, null);
        return result;
    }
}
