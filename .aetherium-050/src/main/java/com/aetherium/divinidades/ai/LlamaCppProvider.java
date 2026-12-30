package com.aetherium.divinidades.ai;

import java.io.IOException;
import java.time.Duration;

/** Proveedor para llama.cpp en modo servidor (llama-server). */
public final class LlamaCppProvider implements InferenceProvider {
    private final String baseUrl;
    private final String label;
    private final double temperature;
    private final HttpInference http;

    public LlamaCppProvider(String baseUrl, String label, double temperature, long timeoutMillis) {
        this.baseUrl = OllamaProvider.stripSlash(baseUrl);
        this.label = label;
        this.temperature = temperature;
        this.http = new HttpInference(Duration.ofMillis(timeoutMillis));
    }

    @Override public String name() { return "llama.cpp:" + label; }

    @Override public String generate(InferenceRequest r) throws IOException, InterruptedException {
        String body = "{\"prompt\":" + MiniJson.quote(r.prompt()) + ",\"n_predict\":" + r.maxTokens()
                + ",\"temperature\":" + temperature + ",\"stream\":false}";
        String text = MiniJson.extractString(http.postJson(baseUrl + "/completion", body), "content");
        if (text == null) throw new IOException("Respuesta de llama.cpp sin campo 'content'.");
        return text;
    }

    @Override public boolean ping() { return http.ok(baseUrl + "/health"); }
}
