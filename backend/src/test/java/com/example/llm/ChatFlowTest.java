package com.example.llm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest(properties = "llm.mode=mock")
@AutoConfigureMockMvc
class ChatFlowTest {
    @Autowired MockMvc mvc;
    @Test void bothStagesReceivePromptAndSecondReceivesFirstAnswer() throws Exception {
        mvc.perform(post("/api/chat").contentType("application/json").content("{\"prompt\":\"Explain Camel\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mode").value("mock"))
            .andExpect(jsonPath("$.first.text", containsString("Explain Camel")))
            .andExpect(jsonPath("$.second.text", containsString("[Mock generator] Received your prompt: Explain Camel")));
    }
    @Test void rejectsBlankPrompt() throws Exception {
        mvc.perform(post("/api/chat").contentType("application/json").content("{\"prompt\":\"  \"}"))
            .andExpect(status().isBadRequest());
    }
}
