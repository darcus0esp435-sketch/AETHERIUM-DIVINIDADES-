package com.aetherium.divinidades.ai;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** Contenedor del motor de IA: permite cambiar de modelo o de proveedor sin reiniciar y funciona aunque no haya motor configurado. */
public final class AiHolder {
    private volatile AiEngine engine;

    public AiHolder(AiEngine engine) { this.engine = engine; }

    public AiEngine engine() { return engine; }

    /** Sustituye el motor y cierra el anterior. */
    public void replace(AiEngine next) {
        AiEngine old = this.engine;
        this.engine = next;
        if (old != null) old.close();
    }

    public CompletableFuture<Optional<String>> submit(InferenceRequest request) {
        AiEngine e = engine;
        return e == null ? CompletableFuture.completedFuture(Optional.empty()) : e.submit(request);
    }

    public boolean isOnline() {
        AiEngine e = engine;
        return e != null && e.isOnline();
    }

    public void close() {
        AiEngine e = engine;
        engine = null;
        if (e != null) e.close();
    }
}
