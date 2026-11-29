package com.techorda.neuro.module3.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.techorda.neuro.module3.llm.ModelApiException;
import com.techorda.neuro.module3.rag.RagAnswer;
import com.techorda.neuro.module3.rag.RagService;
import com.techorda.neuro.module3.rag.SourceReference;
import com.techorda.neuro.module3.store.KnowledgeBaseRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ChatController.class)
class ChatControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RagService ragService;

    @MockitoBean
    private KnowledgeBaseRepository repository;

    private static String json(String question, String extra) {
        return "{\"question\":" + (question == null ? "null" : "\"" + question + "\"") + extra + "}";
    }

    @Test
    void chat_validRequest_returnsAnswerWithSources() throws Exception {
        SourceReference source = new SourceReference(1, "incident-response", "Incident Response Process",
                "Incident Response Process > Severity levels", "process", "3.0", "SEV1: 5 minutes.", 1, 2, 0.03);
        when(ragService.ask("How fast?", "process", true)).thenReturn(new RagAnswer("How fast?", "SEV1 time",
                "5 minutes [1].", "No idea.", List.of(source), 12, 340, "chat-model", "embed-model"));

        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                        .content(json(" How fast? ", ",\"category\":\"process\",\"compare\":true")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("5 minutes [1]."))
                .andExpect(jsonPath("$.baselineAnswer").value("No idea."))
                .andExpect(jsonPath("$.searchQuery").value("SEV1 time"))
                .andExpect(jsonPath("$.sources[0].documentId").value("incident-response"))
                .andExpect(jsonPath("$.sources[0].index").value(1));
    }

    @Test
    void chat_blankQuestion_isRejectedWithoutCallingTheModel() throws Exception {
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content(json("   ", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(ragService);
    }

    @Test
    void chat_missingQuestion_isRejected() throws Exception {
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        verify(ragService, never()).ask(any(), any(), eq(false));
    }

    @Test
    void chat_tooLongQuestion_isRejected() throws Exception {
        String tooLong = "q".repeat(ChatRequest.MAX_QUESTION_CHARS + 1);

        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content(json(tooLong, "")))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(ragService);
    }

    @Test
    void chat_modelFailure_isReportedAsBadGatewayWithoutStackTrace() throws Exception {
        when(ragService.ask(any(), any(), eq(false))).thenThrow(new ModelApiException("Model API is unreachable"));

        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content(json("Hello?", "")))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("Model API is unreachable"))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void categories_returnsIndexedCategories() throws Exception {
        when(repository.findCategories()).thenReturn(List.of("hr", "process"));

        mvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("hr"))
                .andExpect(jsonPath("$[1]").value("process"));
    }
}
