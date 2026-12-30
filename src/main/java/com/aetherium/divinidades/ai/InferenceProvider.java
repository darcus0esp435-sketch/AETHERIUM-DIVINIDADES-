package com.aetherium.divinidades.ai;

import java.io.IOException;

/** Motor de inferencia intercambiable. Las implementaciones son bloqueantes: el AiEngine las ejecuta fuera del hilo del servidor. */
public interface InferenceProvider {
    String name();
    /** Genera texto o lanza IOException si el motor no responde o devuelve un error. */
    String generate(InferenceRequest request) throws IOException, InterruptedException;
    /** Comprobación ligera de que el motor está vivo. */
    boolean ping();
}
