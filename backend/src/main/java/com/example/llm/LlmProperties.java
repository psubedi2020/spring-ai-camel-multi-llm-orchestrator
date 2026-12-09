package com.example.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

@ConfigurationProperties("llm")
@Validated
public record LlmProperties(@NotNull Mode mode, @Min(1) @Max(600) int timeoutSeconds,
                            @NotNull @Valid Provider first, @NotNull @Valid Provider second) {
    public enum Mode { MOCK, LIVE }
    public record Provider(@NotBlank String url, @NotBlank String model, String apiKey,
                           @NotBlank String systemPrompt) {
        // Avoid accidentally exposing credentials when logging configuration.
        @Override public String toString() { return "Provider[model=" + model + "]"; }
    }
}
