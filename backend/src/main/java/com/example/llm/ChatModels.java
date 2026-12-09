package com.example.llm;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class ChatModels {
    private ChatModels() {}
    public record ChatRequest(@NotBlank @Size(max = 12000) String prompt) {}
    public record ModelAnswer(String model, String text, long elapsedMs) {}
    public record ChatResponse(String mode, ModelAnswer first, ModelAnswer second, long elapsedMs) {}
    public record ApiError(String message) {}
}
