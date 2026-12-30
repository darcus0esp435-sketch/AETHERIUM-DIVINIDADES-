package com.aetherium.divinidades.awareness;

import com.aetherium.divinidades.emotions.EmotionalState;
import com.aetherium.divinidades.identity.DivineProfile;

/** Receptor de acontecimientos que una divinidad ha decidido atender. Se invoca fuera del hilo principal. */
@FunctionalInterface
public interface ObservationListener {
    record Observed(DivineProfile profile, Observation observation, InterestLevel previous, InterestLevel level,
                    EmotionalState mood) {}

    void onObserved(Observed observed);
}
