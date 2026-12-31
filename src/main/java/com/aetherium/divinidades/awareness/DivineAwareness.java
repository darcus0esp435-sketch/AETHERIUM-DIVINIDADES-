package com.aetherium.divinidades.awareness;

import com.aetherium.divinidades.emotions.EmotionRules;
import com.aetherium.divinidades.emotions.EmotionService;
import com.aetherium.divinidades.emotions.EmotionalState;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.memory.DivineMemoryStore;

import java.sql.SQLException;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * Percepción del mundo. Recibe acontecimientos reales, decide qué divinidades les prestan atención según sus
 * intereses, actualiza su interés y emociones, guarda la observación y avisa a los módulos suscritos.
 */
public final class DivineAwareness {
    public record StoredObservation(long id, String entityId, UUID playerId, String playerName, ObservationType type,
                                    String detail, int significance, long createdAt, boolean shared) {}

    /** Marca en el detalle de las observaciones que provienen del chat divino (no deben generar patrocinios). */
    public static final String CHAT_MARK = "[chat]";

    private final DivineMemoryStore db;
    private final DivineIdentityRegistry identities;
    private final InterestTracker interest;
    private final EmotionService emotions;
    private final Predicate<String> isActive;
    private final Random random;
    private final Logger log;
    private final List<ObservationListener> listeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<Observation>> globalListeners = new CopyOnWriteArrayList<>();

    public DivineAwareness(DivineMemoryStore db, DivineIdentityRegistry identities, InterestTracker interest,
                           EmotionService emotions, Predicate<String> isActive, Random random, Logger log) throws SQLException {
        this.db = db;
        this.identities = identities;
        this.interest = interest;
        this.emotions = emotions;
        this.isActive = isActive;
        this.random = random;
        this.log = log;
        db.update("CREATE TABLE IF NOT EXISTS observations(id INTEGER PRIMARY KEY AUTOINCREMENT, entity_id TEXT NOT NULL, "
                + "player_id TEXT NOT NULL, player_name TEXT NOT NULL, type TEXT NOT NULL, detail TEXT NOT NULL, "
                + "significance INTEGER NOT NULL, created_at INTEGER NOT NULL, shared INTEGER NOT NULL DEFAULT 0)");
        db.update("CREATE INDEX IF NOT EXISTS idx_observations_entity ON observations(entity_id, created_at)");
    }

    public void addListener(ObservationListener listener) { listeners.add(listener); }

    /** Receptor de cada acontecimiento, incluso si ninguna divinidad lo atiende. */
    public void addGlobalListener(Consumer<Observation> listener) { globalListeners.add(listener); }

    public InterestTracker interest() { return interest; }

    /** Procesa un acontecimiento. Seguro de llamar desde un hilo asíncrono. */
    public void observe(Observation obs) {
        for (Consumer<Observation> listener : globalListeners) {
            try { listener.accept(obs); }
            catch (RuntimeException ex) { log.warning("Error en receptor global de observaciones: " + ex.getMessage()); }
        }
        for (DivineProfile profile : identities.all()) {
            try {
                if (!isActive.test(profile.id())) continue;
                if (!notices(profile, obs)) continue;
                long now = obs.at();
                InterestLevel previous = interest.level(profile, profile.id(), obs.playerId(), now);
                int affinity = DomainAffinity.affinity(profile, obs.type());
                int gain = Math.max(1, affinity * obs.significance() / 60);
                interest.add(profile.id(), obs.playerId(), gain, now);
                InterestLevel level = interest.level(profile, profile.id(), obs.playerId(), now);
                EmotionalState mood = emotions.apply(profile.id(), EmotionRules.reactionTo(profile, obs.type(), obs.significance()), now);
                db.update("INSERT INTO observations(entity_id, player_id, player_name, type, detail, significance, created_at) VALUES(?,?,?,?,?,?,?)",
                        profile.id(), obs.playerId().toString(), obs.playerName(), obs.type().name(), obs.detail(), obs.significance(), now);
                db.addEpisode(profile.id(), obs.playerId().toString(), "OBSERVATION",
                        "Observé a " + obs.playerName() + ": " + obs.type() + (obs.detail().isEmpty() ? "" : " (" + obs.detail() + ")"),
                        Math.min(10, 2 + obs.significance() / 2), now, null);
                ObservationListener.Observed observed = new ObservationListener.Observed(profile, obs, previous, level, mood);
                for (ObservationListener l : listeners) {
                    try { l.onObserved(observed); }
                    catch (RuntimeException ex) { log.warning("Error en un receptor de observaciones: " + ex.getMessage()); }
                }
            } catch (SQLException | RuntimeException ex) {
                log.warning("Observación fallida para " + profile.id() + ": " + ex.getMessage());
            }
        }
    }

    /** Cada divinidad tiene sus propios criterios: relevancia por afinidad y significado, con un poco de azar. */
    boolean notices(DivineProfile p, Observation obs) {
        int affinity = DomainAffinity.affinity(p, obs.type());
        int relevance = affinity * obs.significance() / 10;
        int threshold = 25 + p.trait(Trait.PRIDE) / 10 - p.trait(Trait.CURIOSITY) / 10;
        if (relevance < threshold) return false;
        return random.nextInt(100) < 60 + p.trait(Trait.CURIOSITY) / 5;
    }

    /**
     * Refuerza el interés de una divinidad por un jugador a partir de una decisión propia (por ejemplo, después de
     * comentarlo en el chat divino) y avisa a los módulos suscritos. No crea una observación nueva.
     */
    public void reinforce(DivineProfile profile, UUID playerId, String playerName, ObservationType type,
                          int significance, int interestDelta, long now) throws SQLException {
        InterestLevel previous = interest.level(profile, profile.id(), playerId, now);
        interest.add(profile.id(), playerId, interestDelta, now);
        InterestLevel level = interest.level(profile, profile.id(), playerId, now);
        EmotionalState mood = emotions.get(profile.id(), now);
        Observation obs = new Observation(playerId, playerName, type, CHAT_MARK + " comentado en el chat divino", significance, now);
        ObservationListener.Observed observed = new ObservationListener.Observed(profile, obs, previous, level, mood);
        for (ObservationListener l : listeners) {
            try { l.onObserved(observed); }
            catch (RuntimeException ex) { log.warning("Error en un receptor de observaciones: " + ex.getMessage()); }
        }
    }

    /** Hechos reales aún no comentados por esa divinidad, del más reciente al más antiguo. */
    public List<StoredObservation> unsharedFacts(String entityId, int limit) throws SQLException {
        return db.query("SELECT id, entity_id, player_id, player_name, type, detail, significance, created_at, shared FROM observations "
                        + "WHERE entity_id=? AND shared=0 ORDER BY significance DESC, created_at DESC LIMIT ?",
                DivineAwareness::map, entityId, Math.max(1, Math.min(50, limit)));
    }

    public List<StoredObservation> recent(String entityId, int limit) throws SQLException {
        return db.query("SELECT id, entity_id, player_id, player_name, type, detail, significance, created_at, shared FROM observations "
                        + "WHERE entity_id=? ORDER BY created_at DESC, id DESC LIMIT ?",
                DivineAwareness::map, entityId, Math.max(1, Math.min(100, limit)));
    }

    public java.util.Optional<StoredObservation> byId(long id) throws SQLException {
        return db.query("SELECT id, entity_id, player_id, player_name, type, detail, significance, created_at, shared FROM observations WHERE id=?",
                DivineAwareness::map, id).stream().findFirst();
    }

    /** Elimina observaciones antiguas ya comentadas. Lo importante ya quedó en la memoria de cada divinidad. */
    public int pruneSharedBefore(long cutoff) throws SQLException {
        return db.update("DELETE FROM observations WHERE shared=1 AND created_at<?", cutoff);
    }

    public void markShared(long observationId) throws SQLException {
        db.update("UPDATE observations SET shared=1 WHERE id=?", observationId);
    }

    private static StoredObservation map(java.sql.ResultSet rs) throws SQLException {
        return new StoredObservation(rs.getLong(1), rs.getString(2), UUID.fromString(rs.getString(3)), rs.getString(4),
                ObservationType.valueOf(rs.getString(5)), rs.getString(6), rs.getInt(7), rs.getLong(8), rs.getInt(9) != 0);
    }
}
