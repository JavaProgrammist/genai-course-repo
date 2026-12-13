package com.techorda.neuro.module4.config;

import com.techorda.neuro.module4.llm.ApiProvider;
import com.techorda.neuro.module4.llm.ModelConnection;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** All tunable settings of the RAG system (prefix {@code rag}). Defaults live in application.yml. */
@Validated
@ConfigurationProperties(prefix = "rag")
public record RagProperties(
        @Valid @NotNull Chat chat,
        @Valid @NotNull Embedding embedding,
        @Valid @NotNull Retrieval retrieval,
        @Valid @NotNull Chunking chunking,
        @Valid @NotNull Search search,
        @Valid @NotNull Ingestion ingestion,
        @Valid @NotNull Evaluation evaluation) {

    /** Chat (generation) model connection. */
    public record Chat(
            @NotNull ApiProvider provider,
            @NotBlank String baseUrl,
            String apiKey,
            @NotBlank String model,
            String apiVersion,
            @NotNull @Min(0) @Max(2) Double temperature,
            @Min(1) Integer maxTokens,
            @NotNull Duration timeout) implements ModelConnection {

        @Override
        public String toString() {
            return "Chat[provider=" + provider + ", baseUrl=" + baseUrl + ", model=" + model + ", apiKey=****]";
        }
    }

    /** Embedding model connection. */
    public record Embedding(
            @NotNull ApiProvider provider,
            @NotBlank String baseUrl,
            String apiKey,
            @NotBlank String model,
            String apiVersion,
            @Min(1) int dimensions,
            @Min(1) int batchSize,
            @NotNull Duration timeout) implements ModelConnection {

        @Override
        public String toString() {
            return "Embedding[provider=" + provider + ", baseUrl=" + baseUrl + ", model=" + model
                    + ", dimensions=" + dimensions + ", apiKey=****]";
        }
    }

    /** Hybrid retrieval settings. */
    public record Retrieval(@Min(1) int topK, @Min(1) int candidates, @Min(1) int rrfK) {
    }

    /** Chunk size limits, in characters. */
    public record Chunking(@Min(100) int maxChars, @Min(0) int overlapChars) {
    }

    /**
     * Search strategy settings.
     *
     * @param strategy         which strategy answers chat questions (see the ChunkSearchStrategy implementations)
     * @param rerankCandidates how many first-stage candidates the re-ranking strategy shows to the LLM
     */
    public record Search(@NotBlank String strategy, @Min(1) int rerankCandidates) {
    }

    /** Where the source documents are and when to index them. */
    public record Ingestion(@NotBlank String dataPath, boolean onStartup) {
    }

    /** Evaluation settings: the simple document-level set and the chunk-level benchmark. */
    public record Evaluation(@NotBlank String questionsPath, @NotBlank String benchmarkPath) {
    }
}
