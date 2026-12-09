package com.example.llm;

import jakarta.validation.Valid;
import org.apache.camel.ProducerTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import static com.example.llm.ChatModels.*;

@RestController
@RequestMapping("/api")
public class ChatController {
    private final ProducerTemplate camel;
    public ChatController(ProducerTemplate camel) { this.camel = camel; }

    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return camel.requestBody("direct:chat", request.prompt(), ChatResponse.class);
    }

    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalidPrompt() {
        return ResponseEntity.badRequest().body(new ApiError("Enter a prompt of 1–12,000 characters."));
    }

    @ExceptionHandler(org.apache.camel.CamelExecutionException.class)
    public ResponseEntity<ApiError> providerFailure(Exception ex) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof LlmClient.ProviderException failure) {
                return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(new ApiError(failure.getMessage()));
            }
            cause = cause.getCause();
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiError("Orchestration failed."));
    }
}
