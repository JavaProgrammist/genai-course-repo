package com.techorda.neuro.module3.rag;

import com.techorda.neuro.module3.config.RagProperties;
import com.techorda.neuro.module3.embedding.EmbeddingClient;
import com.techorda.neuro.module3.llm.LlmClient;
import com.techorda.neuro.module3.llm.ModelApiException;
import com.techorda.neuro.module3.retrieval.RetrievedChunk;
import com.techorda.neuro.module3.retrieval.Retriever;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The RAG pipeline: (optionally) rewrite the question into a search query, convert it to an embedding and
 * search the database, then give the LLM the original question together with the found documents in one prompt.
 */
@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);
    private static final long NANOS_PER_MILLI = 1_000_000L;

    private final Retriever retriever;
    private final LlmClient llmClient;
    private final EmbeddingClient embeddingClient;
    private final PromptBuilder promptBuilder;
    private final RagProperties properties;

    /** @param properties used for the number of chunks to retrieve and the query rewrite switch */
    public RagService(Retriever retriever, LlmClient llmClient, EmbeddingClient embeddingClient,
                      PromptBuilder promptBuilder, RagProperties properties) {
        this.retriever = retriever;
        this.llmClient = llmClient;
        this.embeddingClient = embeddingClient;
        this.promptBuilder = promptBuilder;
        this.properties = properties;
    }

    /**
     * Answers a question from the knowledge base. If nothing is found, the fixed "not found" reply is returned
     * and the LLM is not called at all.
     *
     * @param question       the user's question
     * @param category       optional document category filter
     * @param compareWithout also ask the plain model (no documents) for comparison
     * @return the answer with its sources, timings and the models used
     * @throws ModelApiException if the embedding or the answer call fails
     */
    public RagAnswer ask(String question, String category, boolean compareWithout) {
        long retrievalStart = System.nanoTime();
        String searchQuery = buildSearchQuery(question);
        List<RetrievedChunk> chunks = retriever.retrieve(searchQuery, category, properties.retrieval().topK());
        long retrievalMs = elapsedMs(retrievalStart);

        long generationStart = System.nanoTime();
        String answer = chunks.isEmpty()
                ? PromptBuilder.NOT_FOUND_REPLY
                : llmClient.complete(promptBuilder.answerMessages(question, chunks));
        long generationMs = elapsedMs(generationStart);

        String baseline = compareWithout ? llmClient.complete(promptBuilder.baselineMessages(question)) : null;
        log.info("Question answered: retrievedChunks={}, retrievalMs={}, generationMs={}, compared={}",
                chunks.size(), retrievalMs, generationMs, compareWithout);
        return new RagAnswer(question, searchQuery, answer, baseline, toReferences(chunks),
                retrievalMs, generationMs, llmClient.modelName(), embeddingClient.modelName());
    }

    /** Returns the LLM-rewritten query, or the original question if rewriting is off, fails or gives nothing. */
    private String buildSearchQuery(String question) {
        if (!properties.queryRewrite().enabled()) {
            return question;
        }
        try {
            String rewritten = promptBuilder.cleanSearchQuery(
                    llmClient.complete(promptBuilder.rewriteMessages(question)));
            return rewritten.isEmpty() ? question : rewritten;
        } catch (ModelApiException e) {
            // Rewriting only improves recall; the original question is still a valid query.
            log.warn("Query rewrite failed, searching with the original question: {}", e.getMessage());
            return question;
        }
    }

    /** Converts the chunks to the numbered sources shown to the user; numbers match the citations in the answer. */
    private static List<SourceReference> toReferences(List<RetrievedChunk> chunks) {
        List<SourceReference> references = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk retrieved = chunks.get(i);
            var hit = retrieved.chunk();
            references.add(new SourceReference(i + 1, hit.documentId(), hit.documentTitle(), hit.headingPath(),
                    hit.category(), hit.version(), hit.content(), retrieved.vectorRank(), retrieved.textRank(),
                    retrieved.fusedScore()));
        }
        return List.copyOf(references);
    }

    /** Milliseconds passed since a {@link System#nanoTime()} reading. */
    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / NANOS_PER_MILLI;
    }
}
