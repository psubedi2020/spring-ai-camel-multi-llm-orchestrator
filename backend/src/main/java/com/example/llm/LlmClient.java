package com.example.llm;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import static com.example.llm.ChatModels.*;

@Service
public class LlmClient {
    private final LlmProperties config;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    public LlmClient(LlmProperties config, ObjectMapper json) {
        this.config = config;
        this.json = json;
    }

    public ModelAnswer complete(LlmProperties.Provider provider, String input, String stage) {
        long start = System.nanoTime();
        if (config.mode() == LlmProperties.Mode.MOCK) {
            String text = stage.equals("first")
                ? "[Mock generator] Received your prompt: " + input
                : "[Mock reviewer] Received the original prompt and first answer. "
                  + "This is a simulated review, not AI inference.\n\n" + input;
            return new ModelAnswer(provider.model(), text, elapsed(start));
        }
        try {
            URI uri = URI.create(provider.url());
            boolean loopback = "http".equalsIgnoreCase(uri.getScheme()) &&
                List.of("localhost", "127.0.0.1", "[::1]").contains(uri.getHost() == null ? "" : uri.getHost());
            if ((!"https".equalsIgnoreCase(uri.getScheme()) && !loopback) || uri.getHost() == null || uri.getUserInfo() != null) {
                throw new ProviderException(stage, "Invalid provider URL; use HTTPS or local HTTP.");
            }
            var messages = List.of(Map.of("role", "system", "content", provider.systemPrompt()),
                                   Map.of("role", "user", "content", input));
            String payload = json.writeValueAsString(Map.of("model", provider.model(),
                    "messages", messages, "stream", false));
            var builder = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(config.timeoutSeconds()))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload));
            if (provider.apiKey() != null && !provider.apiKey().isBlank()) {
                builder.header("Authorization", "Bearer " + provider.apiKey());
            }
            var response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ProviderException(stage, "Provider returned HTTP " + response.statusCode());
            }
            JsonNode content = json.readTree(response.body()).path("choices").path(0).path("message").path("content");
            if (!content.isTextual() || content.asText().isBlank()) {
                throw new ProviderException(stage, "Provider returned no text answer.");
            }
            return new ModelAnswer(provider.model(), content.asText(), elapsed(start));
        } catch (ProviderException e) {
            throw e;
        } catch (HttpTimeoutException e) {
            throw new ProviderException(stage, "Provider timed out.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderException(stage, "Provider call interrupted.");
        } catch (Exception e) {
            // Never return raw upstream bodies, credentials or prompts in errors.
            throw new ProviderException(stage, "Provider connection or response failed.");
        }
    }

    static long elapsed(long start) { return (System.nanoTime() - start) / 1_000_000; }

    public static class ProviderException extends RuntimeException {
        public ProviderException(String stage, String message) { super(stage + ": " + message); }
    }
}
