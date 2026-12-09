package com.example.llm;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "llm.mode=live")
@AutoConfigureMockMvc
class LiveProviderFlowTest {
    static final AtomicReference<String> firstRequest = new AtomicReference<>();
    static final AtomicReference<String> secondRequest = new AtomicReference<>();
    static final AtomicReference<String> auth = new AtomicReference<>();
    static HttpServer server;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/first", exchange -> {
            try (exchange) {
                firstRequest.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
                boolean fail = firstRequest.get().contains("trigger-upstream-failure");
                byte[] body = (fail ? "private-upstream-error-body" : "{\"choices\":[{\"message\":{\"content\":\"draft answer\"}}]}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(fail ? 429 : 200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.createContext("/second", exchange -> {
            try (exchange) {
                secondRequest.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] body = "{\"choices\":[{\"message\":{\"content\":\"reviewed answer\"}}]}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        registry.add("llm.first.url", () -> base + "/first");
        registry.add("llm.second.url", () -> base + "/second");
        registry.add("llm.first.api-key", () -> "test-only-key");
        registry.add("llm.second.api-key", () -> "");
    }

    @Test void sendsDraftAndOriginalPromptToSecondProvider() throws Exception {
        mvc.perform(post("/api/chat").contentType("application/json").content("{\"prompt\":\"Explain Camel\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("live"))
            .andExpect(jsonPath("$.first.text").value("draft answer"))
            .andExpect(jsonPath("$.second.text").value("reviewed answer"));
        assertEquals("Bearer test-only-key", auth.get());
        assertEquals("Explain Camel", json.readTree(firstRequest.get()).path("messages").path(1).path("content").asText());
        var handoff = json.readTree(json.readTree(secondRequest.get()).path("messages").path(1).path("content").asText());
        assertEquals("Explain Camel", handoff.path("originalPrompt").asText());
        assertEquals("draft answer", handoff.path("firstAnswer").asText());
    }

    @Test void failureStopsRouteAndRedactsUpstreamBody() throws Exception {
        secondRequest.set(null);
        mvc.perform(post("/api/chat").contentType("application/json").content("{\"prompt\":\"trigger-upstream-failure\"}"))
            .andExpect(status().isBadGateway())
            .andExpect(jsonPath("$.message").value("first: Provider returned HTTP 429"));
        assertNull(secondRequest.get());
    }
    @AfterAll static void stopServer() { if (server != null) server.stop(0); }
}
