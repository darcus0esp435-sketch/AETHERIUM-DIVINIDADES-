package com.aetherium.divinidades.social;

import com.aetherium.divinidades.ai.AiHolder;
import com.aetherium.divinidades.ai.InferenceRequest;
import com.aetherium.divinidades.ai.LocalLineGenerator;
import com.aetherium.divinidades.ai.OutputFilter;
import com.aetherium.divinidades.ai.PromptBuilder;
import com.aetherium.divinidades.awareness.DivineAwareness;
import com.aetherium.divinidades.awareness.DivineAwareness.StoredObservation;
import com.aetherium.divinidades.brain.DecisionEngine;
import com.aetherium.divinidades.emotions.EmotionService;
import com.aetherium.divinidades.emotions.EmotionalState;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.identity.Trait;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.relationships.SocialFeeling;
import com.aetherium.divinidades.relationships.SocialGraph;
import com.aetherium.divinidades.social.ChatStore.Conversation;
import com.aetherium.divinidades.state.AutonomyControl;
import com.aetherium.divinidades.state.DivineStateStore;

import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.logging.Logger;

/**
 * Vida social autónoma de las divinidades. Se actualiza por intervalos y por prioridades (nunca por tick del servidor),
 * guarda cada conversación para poder retomarla tras un reinicio y usa la IA local solo para redactar las líneas, con
 * alternativa local cuando no está disponible. Cada divinidad decide si habla, con quién y cuándo; el silencio es válido.
 */
public final class SocialEngine {
    public record Config(int maxActive, long startCooldownMillis, long minDelayMillis, long maxDelayMillis,
                         int minTurns, int maxTurns, long silenceRestMillis, int maxLineChars) {
        public static Config defaults() { return new Config(2, 90_000L, 15_000L, 60_000L, 3, 5, 600_000L, 280); }
    }

    private final DivineMemoryStore db;
    private final ChatStore chat;
    private final DivineStateStore state;
    private final DivineIdentityRegistry identities;
    private final DecisionEngine brain;
    private final EmotionService emotions;
    private final SocialGraph graph;
    private final DivineAwareness awareness;
    private final AutonomyControl autonomy;
    private final Predicate<String> isActive;
    private final AiHolder ai;
    private final BooleanSupplier playersOnline;
    private final BiConsumer<DivineProfile, String> legacyMirror;
    private final Random random;
    private final Config cfg;
    private final Logger log;
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();
    private volatile long lastStart;

    public SocialEngine(DivineMemoryStore db, ChatStore chat, DivineStateStore state, DivineIdentityRegistry identities,
                        DecisionEngine brain, EmotionService emotions, SocialGraph graph, DivineAwareness awareness,
                        AutonomyControl autonomy, Predicate<String> isActive, AiHolder ai, BooleanSupplier playersOnline,
                        BiConsumer<DivineProfile, String> legacyMirror, Random random, Config cfg, Logger log) {
        this.db = db; this.chat = chat; this.state = state; this.identities = identities; this.brain = brain;
        this.emotions = emotions; this.graph = graph; this.awareness = awareness; this.autonomy = autonomy;
        this.isActive = isActive; this.ai = ai; this.playersOnline = playersOnline; this.legacyMirror = legacyMirror;
        this.random = random; this.cfg = cfg; this.log = log;
    }

    /** Un paso del planificador. Seguro de llamar fuera del hilo principal; puede ejecutarse a intervalos largos. */
    public void tick(long now) {
        try {
            advanceOpen(now);
            maybeStart(now);
        } catch (SQLException | RuntimeException ex) {
            log.warning("Fallo en la vida social divina: " + ex.getMessage());
        }
    }

    /** Descarta la actividad pendiente de una divinidad sin tocar su identidad ni su memoria. */
    public void resetTasks(String entityId, long now) throws SQLException {
        for (Conversation c : chat.open()) if (c.participants().contains(entityId)) chat.close(c.id(), now);
        state.remove(entityId, "rest-until");
    }

    // ------------------------------------------------------------------ turnos

    private void advanceOpen(long now) throws SQLException {
        for (Conversation c : chat.open()) {
            if (c.nextTurnAt() > now) continue;
            if (!inFlight.add(c.id())) continue;
            String speakerId = c.participants().get(c.turns() % c.participants().size());
            Optional<DivineProfile> speaker = identities.get(speakerId);
            if (speaker.isEmpty() || !isActive.test(speakerId)) {
                finish(c, now);
                inFlight.remove(c.id());
                continue;
            }
            CompletableFuture<String> line;
            try { line = generate(c, speaker.get(), now); }
            catch (SQLException | RuntimeException ex) { inFlight.remove(c.id()); throw ex; }
            line.whenComplete((text, err) -> {
                try {
                    long at = System.currentTimeMillis();
                    if (err != null || text == null) {
                        chat.scheduleNext(c.id(), at + cfg.maxDelayMillis());
                    } else {
                        chat.addMessage(c.id(), c.channel(), c.isPublic(), speakerId, text, at);
                        if (c.isPublic() && legacyMirror != null) legacyMirror.accept(speaker.get(), text);
                        if (c.turns() + 1 >= c.maxTurns()) finish(c, at);
                        else chat.scheduleNext(c.id(), at + cfg.minDelayMillis()
                                + (long) (random.nextDouble() * Math.max(1, cfg.maxDelayMillis() - cfg.minDelayMillis())));
                    }
                } catch (SQLException | RuntimeException ex) {
                    log.warning("No se pudo guardar el turno de conversación: " + ex.getMessage());
                } finally {
                    inFlight.remove(c.id());
                }
            });
        }
    }

    private CompletableFuture<String> generate(Conversation c, DivineProfile speaker, long now) throws SQLException {
        EmotionalState mood = emotions.get(speaker.id(), now);
        com.aetherium.divinidades.emotions.Mood dominant = mood.dominant();
        String topic = c.topic();
        String local = LocalLineGenerator.line(speaker, dominant, topic, random);
        if (ai == null || autonomy.isAiSuspended(speaker.id())) return CompletableFuture.completedFuture(local);
        List<String> recent = new ArrayList<>();
        for (ChatStore.Message m : chat.recentInConversation(c.id(), 6)) recent.add(nameOf(m.speakerId()) + ": " + m.text());
        List<String> memories = new ArrayList<>();
        for (DivineMemoryStore.Episode e : db.important(speaker.id(), 6, 3)) memories.add(e.summary());
        List<String> facts = new ArrayList<>();
        if (c.factId() > 0) awareness.byId(c.factId()).ifPresent(o -> facts.add(FactText.describe(o)));
        StringBuilder partners = new StringBuilder();
        for (String id : c.participants()) if (!id.equals(speaker.id())) partners.append(partners.length() == 0 ? "" : " y ").append(nameOf(id));
        String prompt = PromptBuilder.conversationTurn(speaker, dominant, partners.length() == 0 ? "tus pensamientos" : partners.toString(),
                topic, facts, recent, memories);
        return ai.submit(new InferenceRequest(prompt, 120, 5, false))
                .thenApply(opt -> opt.flatMap(t -> OutputFilter.clean(t, speaker.displayName(), cfg.maxLineChars())).orElse(local));
    }

    // ------------------------------------------------------------------ inicio de conversaciones

    private void maybeStart(long now) throws SQLException {
        List<Conversation> open = chat.open();
        if (open.size() >= cfg.maxActive() || now - lastStart < cfg.startCooldownMillis()) return;
        Set<String> busy = new HashSet<>();
        for (Conversation c : open) busy.addAll(c.participants());
        List<DivineProfile> eligible = new ArrayList<>();
        for (DivineProfile p : identities.all()) {
            if (busy.contains(p.id()) || !isActive.test(p.id()) || !autonomy.isAutonomous(p.id())) continue;
            if (state.getLong(p.id(), "rest-until", 0) > now) continue;
            eligible.add(p);
        }
        if (eligible.isEmpty()) return;
        Collections.shuffle(eligible, random);
        int examined = 0;
        for (DivineProfile initiator : eligible) {
            if (++examined > 3) break;
            List<StoredObservation> facts = awareness.unsharedFacts(initiator.id(), 3);
            EmotionalState mood = emotions.get(initiator.id(), now);
            boolean past = db.countEpisodes(initiator.id()) >= 5;
            DecisionEngine.Context ctx = new DecisionEngine.Context(initiator, mood, playersOnline.getAsBoolean(),
                    eligible.size() > 1, !facts.isEmpty(), !facts.isEmpty(), past);
            boolean started = switch (brain.decide(ctx, random).intent()) {
                case CHAT_WITH_DIVINITY, SHARE_DISCOVERY -> beginChat(initiator, eligible, facts, now, 2);
                case HOST_MEETING -> beginChat(initiator, eligible, facts, now, 3);
                case REMINISCE -> beginReminiscence(initiator, now);
                default -> false;
            };
            if (started) { lastStart = now; return; }
            // El silencio es un comportamiento válido: descansa antes de volver a decidir.
            state.putLong(initiator.id(), "rest-until", now + cfg.silenceRestMillis(), now);
        }
    }

    private boolean beginChat(DivineProfile initiator, List<DivineProfile> eligible, List<StoredObservation> facts,
                              long now, int groupSize) throws SQLException {
        List<DivineProfile> partners = new ArrayList<>();
        Map<String, Double> scores = new HashMap<>();
        for (DivineProfile p : eligible) {
            if (p.id().equals(initiator.id())) continue;
            int affinity = graph.affinity(initiator.id(), p.id());
            if (affinity <= -60) continue; // no soporta a esta entidad
            scores.put(p.id(), affinity * 0.5 + sharedInterests(initiator, p) * 12 + random.nextInt(20));
            partners.add(p);
        }
        if (partners.isEmpty()) return false;
        partners.sort((a, b) -> Double.compare(scores.get(b.id()), scores.get(a.id())));
        List<String> participants = new ArrayList<>();
        participants.add(initiator.id());
        for (int i = 0; i < Math.min(groupSize - 1, partners.size()); i++) participants.add(partners.get(i).id());

        String topic = "AETHERIUM";
        long factId = 0;
        UUID player = null;
        String playerName = null;
        Channel channel = participants.size() > 2 ? Channel.MEETING : Channel.UNIVERSAL;
        boolean isPublic = true;
        if (!facts.isEmpty()) {
            StoredObservation fact = facts.get(0);
            topic = "lo que hizo " + fact.playerName();
            factId = fact.id();
            player = fact.playerId();
            playerName = fact.playerName();
            if (participants.size() == 2) channel = Channel.THEMATIC;
        } else {
            String shared = firstSharedInterest(initiator, partners.get(0));
            if (shared != null) topic = shared;
            if (participants.size() == 2 && graph.affinity(initiator.id(), partners.get(0).id()) >= 40 && random.nextInt(100) < 30) {
                channel = Channel.PRIVATE;
                isPublic = false;
            }
        }
        int span = Math.max(1, cfg.maxTurns() - cfg.minTurns() + 1);
        int turns = cfg.minTurns() + random.nextInt(span) + (participants.size() > 2 ? 2 : 0);
        chat.create(channel, isPublic, topic, participants, turns, now + 2_000L, now, factId, player, playerName);
        return true;
    }

    private boolean beginReminiscence(DivineProfile who, long now) throws SQLException {
        List<DivineMemoryStore.Episode> memories = db.important(who.id(), 5, 5);
        if (memories.isEmpty()) return false;
        DivineMemoryStore.Episode e = memories.get(random.nextInt(memories.size()));
        String text = e.summary().length() > 90 ? e.summary().substring(0, 90) + "…" : e.summary();
        chat.create(Channel.UNIVERSAL, true, "un recuerdo mío: " + text, List.of(who.id()), 1, now + 2_000L, now, 0, null, null);
        return true;
    }

    // ------------------------------------------------------------------ cierre y consecuencias

    private void finish(Conversation c, long now) throws SQLException {
        chat.close(c.id(), now);
        List<String> ids = c.participants();
        for (String id : ids) {
            for (String other : ids) {
                if (id.equals(other)) continue;
                db.addEpisode(id, other, "CONVERSATION", "Conversé con " + nameOf(other) + " sobre " + c.topic(),
                        c.factId() > 0 ? 5 : 3, now, "conv:" + c.id() + ":" + id + ":" + other);
                relate(id, other, now);
            }
            if (ids.size() == 1) db.addEpisode(id, null, "REMINISCENCE", "Recordé en voz alta: " + c.topic(), 3, now, "conv:" + c.id() + ":" + id);
        }
        if (c.factId() > 0) {
            Optional<StoredObservation> fact = awareness.byId(c.factId());
            if (fact.isPresent()) {
                awareness.markShared(c.factId());
                // La conversación provoca decisiones reales: quienes hablaron del jugador se interesan más por él.
                for (String id : ids) {
                    Optional<DivineProfile> profile = identities.get(id);
                    if (profile.isEmpty()) continue;
                    StoredObservation o = fact.get();
                    awareness.reinforce(profile.get(), o.playerId(), o.playerName(), o.type(), Math.max(3, o.significance() - 2), 4, now);
                }
            }
        }
    }

    private void relate(String aId, String bId, long now) throws SQLException {
        Optional<DivineProfile> a = identities.get(aId), b = identities.get(bId);
        if (a.isEmpty() || b.isEmpty()) return;
        if (!graph.know(aId, bId)) graph.adjust(aId, bId, SocialFeeling.CURIOSITY, 10, now);
        DivineProfile pa = a.get(), pb = b.get();
        int clash = (pa.trait(Trait.PRIDE) + pa.trait(Trait.TEMPER) + pb.trait(Trait.PRIDE) + pb.trait(Trait.TEMPER)) / 4;
        int warmth = (pa.trait(Trait.EMPATHY) + pb.trait(Trait.EMPATHY) + pa.trait(Trait.HUMOR) + pb.trait(Trait.HUMOR)) / 4;
        if (clash >= 65 && random.nextInt(100) < clash / 2) {
            graph.adjust(aId, bId, SocialFeeling.RIVALRY, 4, now);
            graph.adjust(aId, bId, SocialFeeling.ANTIPATHY, 1, now);
        } else if (warmth >= 45) {
            graph.adjust(aId, bId, SocialFeeling.FRIENDSHIP, 3, now);
            graph.adjust(aId, bId, SocialFeeling.TRUST, 1, now);
        } else {
            graph.adjust(aId, bId, SocialFeeling.RESPECT, 1, now);
        }
    }

    // ------------------------------------------------------------------ utilidades

    private String nameOf(String id) { return identities.get(id).map(DivineProfile::displayName).orElse(id); }

    private static int sharedInterests(DivineProfile a, DivineProfile b) {
        int n = 0;
        for (String i : a.interests()) for (String j : b.interests()) if (i.equalsIgnoreCase(j)) n++;
        return n;
    }

    private static String firstSharedInterest(DivineProfile a, DivineProfile b) {
        for (String i : a.interests()) for (String j : b.interests()) if (i.equalsIgnoreCase(j)) return i;
        return null;
    }
}
