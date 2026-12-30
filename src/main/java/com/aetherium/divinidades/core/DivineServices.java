package com.aetherium.divinidades.core;

import com.aetherium.divinidades.DivinityRecoveryService;
import com.aetherium.divinidades.ai.AiHolder;
import com.aetherium.divinidades.awareness.DivineAwareness;
import com.aetherium.divinidades.bonds.FavorService;
import com.aetherium.divinidades.bonds.FavorabilityService;
import com.aetherium.divinidades.bonds.OfferingService;
import com.aetherium.divinidades.bonds.PactService;
import com.aetherium.divinidades.brain.GoalService;
import com.aetherium.divinidades.emotions.EmotionService;
import com.aetherium.divinidades.manifest.ManifestationDisplay;
import com.aetherium.divinidades.manifest.ManifestationService;
import com.aetherium.divinidades.manifest.PlayerNotifications;
import com.aetherium.divinidades.memory.DivineMemoryStore;
import com.aetherium.divinidades.relationships.SocialGraph;
import com.aetherium.divinidades.social.ChatStore;
import com.aetherium.divinidades.social.SocialEngine;
import com.aetherium.divinidades.sponsorship.BudgetService;
import com.aetherium.divinidades.sponsorship.SponsorshipService;
import com.aetherium.divinidades.sponsorship.TransactionLedger;
import com.aetherium.divinidades.state.AutonomyControl;
import com.aetherium.divinidades.state.DivineStateStore;

/** Conjunto de servicios que dependen de la base de datos. Solo existe cuando la memoria persistente está activa. */
public final class DivineServices {
    public final DivineMemoryStore store;
    public final DivineStateStore state;
    public final EmotionService emotions;
    public final SocialGraph graph;
    public final DivineAwareness awareness;
    public final AutonomyControl autonomy;
    public final GoalService goals;
    public final ChatStore chat;
    public final SocialEngine social;
    public final PactService pacts;
    public final FavorService favors;
    public final FavorabilityService favorability;
    public final OfferingService offerings;
    public final BudgetService budget;
    public final TransactionLedger ledger;
    public final SponsorshipService sponsorship;
    public final ManifestationService manifest;
    public final ManifestationDisplay display;
    public final PlayerNotifications notifications;
    public final AiHolder ai;
    public final DivinityRecoveryService recovery;
    public final PrivateChatService privateChat;

    public DivineServices(DivineMemoryStore store, DivineStateStore state, EmotionService emotions, SocialGraph graph,
                          DivineAwareness awareness, AutonomyControl autonomy, GoalService goals, ChatStore chat,
                          SocialEngine social, PactService pacts, FavorService favors, FavorabilityService favorability,
                          OfferingService offerings, BudgetService budget, TransactionLedger ledger,
                          SponsorshipService sponsorship, ManifestationService manifest, ManifestationDisplay display,
                          PlayerNotifications notifications, AiHolder ai, DivinityRecoveryService recovery,
                          PrivateChatService privateChat) {
        this.store = store; this.state = state; this.emotions = emotions; this.graph = graph; this.awareness = awareness;
        this.autonomy = autonomy; this.goals = goals; this.chat = chat; this.social = social; this.pacts = pacts;
        this.favors = favors; this.favorability = favorability; this.offerings = offerings; this.budget = budget;
        this.ledger = ledger; this.sponsorship = sponsorship; this.manifest = manifest; this.display = display;
        this.notifications = notifications; this.ai = ai; this.recovery = recovery; this.privateChat = privateChat;
    }
}
