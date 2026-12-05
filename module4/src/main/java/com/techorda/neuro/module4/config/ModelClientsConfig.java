package com.techorda.neuro.module4.config;

import com.techorda.neuro.module4.embedding.CachingEmbeddingClient;
import com.techorda.neuro.module4.embedding.EmbeddingClient;
import com.techorda.neuro.module4.embedding.OpenAiCompatibleEmbeddingClient;
import com.techorda.neuro.module4.llm.LlmClient;
import com.techorda.neuro.module4.llm.ModelApiCaller;
import com.techorda.neuro.module4.llm.OpenAiCompatibleLlmClient;
import com.techorda.neuro.module4.llm.Sleeper;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Wires the LLM and embedding clients from {@link RagProperties}. */
@Configuration
public class ModelClientsConfig {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    /** Creates the chat model client used for answering and for query rewriting. */
    @Bean
    LlmClient llmClient(RagProperties properties, RestClient.Builder builder) {
        RagProperties.Chat chat = properties.chat();
        return new OpenAiCompatibleLlmClient(chat, caller(builder, chat.timeout()));
    }

    /** Creates the embedding model client (question embeddings are cached) used for indexing and for questions. */
    @Bean
    EmbeddingClient embeddingClient(RagProperties properties, RestClient.Builder builder) {
        RagProperties.Embedding embedding = properties.embedding();
        return new CachingEmbeddingClient(
                new OpenAiCompatibleEmbeddingClient(embedding, caller(builder, embedding.timeout())),
                CachingEmbeddingClient.DEFAULT_MAX_ENTRIES);
    }

    /** Builds an HTTP caller with a fixed connect timeout and the given read timeout. */
    private static ModelApiCaller caller(RestClient.Builder builder, Duration readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        // clone(): every client gets its own timeouts and does not affect the shared builder.
        return new ModelApiCaller(builder.clone().requestFactory(requestFactory).build(), Sleeper.THREAD_SLEEP);
    }
}
