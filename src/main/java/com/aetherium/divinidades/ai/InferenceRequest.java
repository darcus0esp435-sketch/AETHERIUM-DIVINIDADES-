package com.aetherium.divinidades.ai;

import java.util.Objects;

/** Solicitud de generación de texto. priority: 0 es la más urgente, 9 la menos. */
public record InferenceRequest(String prompt, int maxTokens, int priority, boolean cacheable) {
    public InferenceRequest {
        Objects.requireNonNull(prompt, "prompt");
        if (prompt.isBlank()) throw new IllegalArgumentException("Prompt vacío.");
        maxTokens = Math.max(8, Math.min(512, maxTokens));
        priority = Math.max(0, Math.min(9, priority));
    }
}
