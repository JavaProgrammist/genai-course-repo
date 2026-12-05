package com.techorda.neuro.module4.support;

import com.techorda.neuro.module4.config.RagProperties;
import com.techorda.neuro.module4.llm.ApiProvider;
import java.time.Duration;

/** Ready-made settings for unit tests. */
public final class TestSettings {

    public static final int TOP_K = 3;

    private TestSettings() {
    }

    public static RagProperties.Chat chat(ApiProvider provider, String apiKey) {
        return new RagProperties.Chat(provider, "https://llm.test/", apiKey, "chat-model", "2025-03-01-preview",
                0.0, null, Duration.ofSeconds(5));
    }

    public static RagProperties.Embedding embedding(ApiProvider provider, int dimensions, int batchSize) {
        return new RagProperties.Embedding(provider, "https://llm.test", "secret-key", "embed-model",
                "2025-03-01-preview", dimensions, batchSize, Duration.ofSeconds(5));
    }

    public static RagProperties properties(boolean queryRewrite, String dataPath) {
        return new RagProperties(
                chat(ApiProvider.AZURE, "secret-key"),
                embedding(ApiProvider.AZURE, 8, 16),
                new RagProperties.Retrieval(TOP_K, 10, 60),
                new RagProperties.Chunking(300, 60),
                new RagProperties.Search(queryRewrite ? "rewrite" : "plain", 6),
                new RagProperties.Ingestion(dataPath, false),
                new RagProperties.Evaluation("data/eval/questions.json", "data/eval/benchmark.json"));
    }
}
