package com.techorda.neuro.module3.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.techorda.neuro.module3.support.TestSettings;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OpenAiCompatibleLlmClientTest {

    private static final String URL =
            "https://llm.test/openai/deployments/chat-model/chat/completions?api-version=2025-03-01-preview";

    private MockRestServiceServer server;
    private OpenAiCompatibleLlmClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new OpenAiCompatibleLlmClient(TestSettings.chat(ApiProvider.AZURE, "k"),
                new ModelApiCaller(builder.build(), duration -> { }));
    }

    @Test
    void complete_sendsMessagesAndReturnsTrimmedReply() {
        server.expect(requestTo(URL))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.model").value("chat-model"))
                .andExpect(jsonPath("$.temperature").value(0.0))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].content").value("Hello?"))
                .andExpect(jsonPath("$.max_tokens").doesNotExist())
                .andRespond(withSuccess("""
                        {"choices":[{"message":{"role":"assistant","content":"  Hi there.\\n"}}]}""",
                        MediaType.APPLICATION_JSON));

        String reply = client.complete(List.of(ChatMessage.system("Be brief."), ChatMessage.user("Hello?")));

        assertThat(reply).isEqualTo("Hi there.");
        assertThat(client.modelName()).isEqualTo("chat-model");
        server.verify();
    }

    @Test
    void complete_emptyReply_throws() {
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"choices\":[{\"message\":{\"content\":\"\"}}]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.complete(List.of(ChatMessage.user("Hello?"))))
                .isInstanceOf(ModelApiException.class)
                .hasMessageContaining("empty reply");
    }

    @Test
    void complete_responseWithoutChoices_throws() {
        server.expect(requestTo(URL)).andRespond(withSuccess("{\"error\":\"x\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.complete(List.of(ChatMessage.user("Hello?"))))
                .isInstanceOf(ModelApiException.class);
    }
}
