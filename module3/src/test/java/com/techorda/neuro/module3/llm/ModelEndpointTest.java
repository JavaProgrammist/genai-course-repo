package com.techorda.neuro.module3.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.techorda.neuro.module3.support.TestSettings;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class ModelEndpointTest {

    @Test
    void uri_azureStyle_usesDeploymentPathAndApiVersion() {
        ModelEndpoint endpoint = new ModelEndpoint(TestSettings.chat(ApiProvider.AZURE, "k"));

        assertThat(endpoint.uri(ModelEndpoint.OPERATION_CHAT)).hasToString(
                "https://llm.test/openai/deployments/chat-model/chat/completions?api-version=2025-03-01-preview");
    }

    @Test
    void uri_openAiStyle_appendsOperationToBaseUrl() {
        ModelEndpoint endpoint = new ModelEndpoint(TestSettings.embedding(ApiProvider.OPENAI, 8, 4));

        assertThat(endpoint.uri(ModelEndpoint.OPERATION_EMBEDDINGS)).hasToString("https://llm.test/embeddings");
    }

    @Test
    void applyAuth_azureStyle_usesApiKeyHeader() {
        HttpHeaders headers = new HttpHeaders();

        new ModelEndpoint(TestSettings.chat(ApiProvider.AZURE, "azure-key")).applyAuth(headers);

        assertThat(headers.getFirst("api-key")).isEqualTo("azure-key");
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isNull();
    }

    @Test
    void applyAuth_openAiStyle_usesBearerToken() {
        HttpHeaders headers = new HttpHeaders();

        new ModelEndpoint(TestSettings.chat(ApiProvider.OPENAI, "oa-key")).applyAuth(headers);

        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer oa-key");
        assertThat(headers.getFirst("api-key")).isNull();
    }

    @Test
    void applyAuth_blankKey_failsWithActionableMessage() {
        ModelEndpoint endpoint = new ModelEndpoint(TestSettings.chat(ApiProvider.AZURE, " "));

        assertThatThrownBy(() -> endpoint.applyAuth(new HttpHeaders()))
                .isInstanceOf(ModelApiException.class)
                .hasMessageContaining("GEMINI_API_KEY");
    }

    @Test
    void toString_neverContainsTheApiKey() {
        var chat = TestSettings.chat(ApiProvider.AZURE, "super-secret");
        var embedding = TestSettings.embedding(ApiProvider.AZURE, 8, 4);

        assertThat(new ModelEndpoint(chat).toString()).doesNotContain("super-secret");
        assertThat(chat.toString()).doesNotContain("super-secret");
        assertThat(embedding.toString()).doesNotContain("secret-key");
    }
}
