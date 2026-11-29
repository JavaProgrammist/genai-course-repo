package com.techorda.neuro.module3.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.JsonNode;
import com.techorda.neuro.module3.support.TestSettings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ModelApiCallerTest {

    private static final String URL =
            "https://llm.test/openai/deployments/chat-model/chat/completions?api-version=2025-03-01-preview";
    private static final String OK_BODY = "{\"ok\":true}";

    private final List<Duration> sleeps = new ArrayList<>();
    private MockRestServiceServer server;
    private ModelApiCaller caller;
    private final ModelEndpoint endpoint = new ModelEndpoint(TestSettings.chat(ApiProvider.AZURE, "k"));

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        caller = new ModelApiCaller(builder.build(), sleeps::add);
    }

    @Test
    void post_success_sendsAuthHeaderAndReturnsJson() {
        server.expect(requestTo(URL)).andExpect(header("api-key", "k"))
                .andRespond(withSuccess(OK_BODY, MediaType.APPLICATION_JSON));

        JsonNode response = caller.post(endpoint, ModelEndpoint.OPERATION_CHAT, Map.of("a", 1));

        assertThat(response.path("ok").asBoolean()).isTrue();
        assertThat(sleeps).isEmpty();
        server.verify();
    }

    @Test
    void post_jsonWithPlainTextContentType_isStillParsed() {
        server.expect(requestTo(URL)).andRespond(withSuccess(OK_BODY, MediaType.TEXT_PLAIN));

        JsonNode response = caller.post(endpoint, ModelEndpoint.OPERATION_CHAT, Map.of());

        assertThat(response.path("ok").asBoolean()).isTrue();
        server.verify();
    }

    @Test
    void post_responseIsNotJson_failsWithoutRetryAndShowsBodyStart() {
        server.expect(requestTo(URL)).andRespond(withSuccess("<html>Sign in</html>", MediaType.TEXT_HTML));

        assertThatThrownBy(() -> caller.post(endpoint, ModelEndpoint.OPERATION_CHAT, Map.of()))
                .isInstanceOf(ModelApiException.class)
                .hasMessageContaining("not JSON")
                .hasMessageContaining("Sign in");
        assertThat(sleeps).isEmpty();
        server.verify();
    }

    @Test
    void post_tooManyRequestsThenSuccess_retriesWithBackoff() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(URL)).andRespond(withServerError());
        server.expect(requestTo(URL)).andRespond(withSuccess(OK_BODY, MediaType.APPLICATION_JSON));

        JsonNode response = caller.post(endpoint, ModelEndpoint.OPERATION_CHAT, Map.of());

        assertThat(response.path("ok").asBoolean()).isTrue();
        assertThat(sleeps).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
        server.verify();
    }

    @Test
    void post_clientError_failsImmediatelyWithoutRetry() {
        server.expect(requestTo(URL)).andRespond(withBadRequest().body("bad input").contentType(MediaType.TEXT_PLAIN));

        assertThatThrownBy(() -> caller.post(endpoint, ModelEndpoint.OPERATION_CHAT, Map.of()))
                .isInstanceOf(ModelApiException.class)
                .hasMessageContaining("HTTP 400")
                .hasMessageContaining("bad input")
                .hasMessageNotContaining("api-key");
        assertThat(sleeps).isEmpty();
        server.verify();
    }

    @Test
    void post_serverKeepsFailing_givesUpAfterMaxAttempts() {
        for (int i = 0; i < ModelApiCaller.MAX_ATTEMPTS; i++) {
            server.expect(requestTo(URL)).andRespond(withServerError());
        }

        assertThatThrownBy(() -> caller.post(endpoint, ModelEndpoint.OPERATION_CHAT, Map.of()))
                .isInstanceOf(ModelApiException.class)
                .hasMessageContaining("HTTP 500");
        assertThat(sleeps).hasSize(ModelApiCaller.MAX_ATTEMPTS - 1);
        server.verify();
    }

    @Test
    void post_missingApiKey_failsBeforeAnyRequest() {
        ModelEndpoint noKey = new ModelEndpoint(TestSettings.chat(ApiProvider.AZURE, ""));

        assertThatThrownBy(() -> caller.post(noKey, ModelEndpoint.OPERATION_CHAT, Map.of()))
                .isInstanceOf(ModelApiException.class)
                .hasMessageContaining("not configured");
        server.verify();
    }
}
