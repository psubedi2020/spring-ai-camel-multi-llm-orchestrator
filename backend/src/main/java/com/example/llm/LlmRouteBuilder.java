package com.example.llm;

import tools.jackson.databind.ObjectMapper;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;
import java.util.Map;
import static com.example.llm.ChatModels.*;

@Component
public class LlmRouteBuilder extends RouteBuilder {
    private final LlmClient client;
    private final LlmProperties config;
    private final ObjectMapper json;

    public LlmRouteBuilder(LlmClient client, LlmProperties config, ObjectMapper json) {
        this.client = client;
        this.config = config;
        this.json = json;
    }

    @Override public void configure() {
        // No automatic retries: repeated LLM calls may incur duplicate charges.
        errorHandler(noErrorHandler());

        from("direct:chat").routeId("two-model-pipeline")
            .process(e -> {
                e.setProperty("started", System.nanoTime());
                e.setProperty("originalPrompt", e.getMessage().getBody(String.class));
            })
            .to("direct:generate")
            .setProperty("firstAnswer", body())
            .to("direct:review")
            .process(e -> e.getMessage().setBody(new ChatResponse(
                config.mode().name().toLowerCase(java.util.Locale.ROOT),
                e.getProperty("firstAnswer", ModelAnswer.class),
                e.getMessage().getBody(ModelAnswer.class),
                LlmClient.elapsed(e.getProperty("started", Long.class)))));

        from("direct:generate").routeId("generate-first-answer")
            .process(e -> e.getMessage().setBody(client.complete(config.first(),
                e.getMessage().getBody(String.class), "first")));

        from("direct:review").routeId("review-first-answer")
            .process(e -> {
                var first = e.getProperty("firstAnswer", ModelAnswer.class);
                String reviewInput = json.writeValueAsString(Map.of(
                    "originalPrompt", e.getProperty("originalPrompt", String.class),
                    "firstAnswer", first.text()));
                e.getMessage().setBody(client.complete(config.second(), reviewInput, "second"));
            });
    }
}
