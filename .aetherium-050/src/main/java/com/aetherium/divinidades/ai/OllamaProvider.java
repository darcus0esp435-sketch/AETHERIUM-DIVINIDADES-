package com.aetherium.divinidades.ai;

import java.io.IOException;
import java.time.Duration;

/** Proveedor para Ollama (modelos abiertos cuantizados, ejecución local). */
public final class OllamaProvider implements InferenceProvider {
    private final String baseUrl;
    private final String model;
    private final double temperature;
    private final HttpInference http;

    public OllamaProvider(String baseUrl, String model, double temperature, long timeoutMillis) {
        this.baseUrl = stripSlash(baseUrl);
        this.model = model;
        this.temperature = temperature;
        this.http = new HttpInference(Duration.ofMillis(timeoutMillis));
    }

    @Override public String name() { return "ollama:" + model; }

    @Override public String generate(InferenceRequest r) throws IOException, InterruptedException {
        String body = "{\"model\":" + MiniJson.quote(model) + ",\"prompt\":" + MiniJson.quote(r.prompt())
                + ",\"stream\":false,\"options\":{\"num_predict\":" + r.maxTokens() + ",\"temperature\":" + temperature + "}}";
        String text = MiniJson.extractString(http.postJson(baseUrl + "/api/generate", body), "response");
        if (text == null) throw new IOException("Respuesta de Ollama sin campo 'response'.");
        return text;
    }

    @Override public boolean ping() { return http.ok(baseUrl + "/api/tags"); }

    static String stripSlash(String url) { return url.endsWith("/") ? url.substring(0, url.length() - 1) : url; }
}
