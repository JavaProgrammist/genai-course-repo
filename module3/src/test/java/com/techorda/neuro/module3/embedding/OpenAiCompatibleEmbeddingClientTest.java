package com.techorda.neuro.module3.embedding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.techorda.neuro.module3.llm.ApiProvider;
import com.techorda.neuro.module3.llm.ModelApiCaller;
import com.techorda.neuro.module3.llm.ModelApiException;
import com.techorda.neuro.module3.support.TestSettings;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OpenAiCompatibleEmbeddingClientTest {

    private static final String URL =
            "https://llm.test/openai/deployments/embed-model/embeddings?api-version=2025-03-01-preview";
    private static final int DIMENSIONS = 2;
    private static final int BATCH_SIZE = 2;

    private MockRestServiceServer server;
    private OpenAiCompatibleEmbeddingClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new OpenAiCompatibleEmbeddingClient(TestSettings.embedding(ApiProvider.AZURE, DIMENSIONS, BATCH_SIZE),
                new ModelApiCaller(builder.build(), duration -> { }));
    }

    @Test
    void embedAll_splitsIntoBatchesAndKeepsInputOrder() {
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.input.length()").value(2))
                .andExpect(jsonPath("$.dimensions").value(DIMENSIONS))
                .andExpect(jsonPath("$.model").value("embed-model"))
                // The API may return items in any order: "index" decides.
                .andRespond(withSuccess("""
                        {"data":[{"index":1,"embedding":[3.0,4.0]},{"index":0,"embedding":[1.0,2.0]}]}""",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.input.length()").value(1))
                .andRespond(withSuccess("""
                        {"data":[{"index":0,"embedding":[5.0,6.0]}]}""", MediaType.APPLICATION_JSON));

        List<float[]> vectors = client.embedAll(List.of("a", "b", "c"));

        assertThat(vectors).hasSize(3);
        assertThat(vectors.get(0)).containsExactly(1f, 2f);
        assertThat(vectors.get(1)).containsExactly(3f, 4f);
        assertThat(vectors.get(2)).containsExactly(5f, 6f);
        server.verify();
    }

    @Test
    void embedAll_itemsWithoutIndex_useResponseOrder() {
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"object":"list","data":[{"object":"embedding","embedding":[1.0,2.0]},
                {"object":"embedding","embedding":[3.0,4.0]}]}""", MediaType.APPLICATION_JSON));

        List<float[]> vectors = client.embedAll(List.of("a", "b"));

        assertThat(vectors.get(0)).containsExactly(1f, 2f);
        assertThat(vectors.get(1)).containsExactly(3f, 4f);
    }

    @Test
    void embed_singleText_returnsOneVector() {
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"data\":[{\"index\":0,\"embedding\":[0.5,0.25]}]}", MediaType.APPLICATION_JSON));

        assertThat(client.embed("question")).containsExactly(0.5f, 0.25f);
        assertThat(client.modelName()).isEqualTo("embed-model");
        assertThat(client.dimensions()).isEqualTo(DIMENSIONS);
    }

    @Test
    void embedAll_wrongDimension_failsFast() {
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"data\":[{\"index\":0,\"embedding\":[1.0,2.0,3.0]}]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.embedAll(List.of("a")))
                .isInstanceOf(ModelApiException.class)
                .hasMessageContaining("size 3")
                .hasMessageContaining("expected 2");
    }

    @Test
    void embedAll_missingVectors_failsFast() {
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"data\":[{\"index\":0,\"embedding\":[1.0,2.0]}]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.embedAll(List.of("a", "b")))
                .isInstanceOf(ModelApiException.class)
                .hasMessageContaining("1 vectors for 2 inputs");
    }

    @Test
    void embedAll_duplicateIndex_failsFast() {
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"data":[{"index":0,"embedding":[1.0,2.0]},{"index":0,"embedding":[3.0,4.0]}]}""",
                MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.embedAll(List.of("a", "b")))
                .isInstanceOf(ModelApiException.class)
                .hasMessageContaining("invalid or duplicate index");
    }
}
