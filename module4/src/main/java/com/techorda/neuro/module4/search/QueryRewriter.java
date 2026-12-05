package com.techorda.neuro.module4.search;

import com.techorda.neuro.module4.llm.ChatMessage;
import com.techorda.neuro.module4.llm.LlmClient;
import com.techorda.neuro.module4.llm.ModelApiException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Asks the LLM to turn a question into a short standalone English search query. */
@Component
public class QueryRewriter {

    static final int MAX_QUERY_CHARS = 300;

    private static final Logger log = LoggerFactory.getLogger(QueryRewriter.class);

    private static final String SYSTEM_PROMPT = """
            Rewrite the user's question as one short, standalone search query in English for a search over an \
            engineering handbook. Remove greetings and filler, translate to English if needed, and keep exact names, \
            numbers, and technical terms. Reply with the query only, on a single line.""";

    private final LlmClient llmClient;

    public QueryRewriter(LlmClient llmClient) {
        this.llmClient = llmClient;
    }

    /**
     * Result of a rewrite.
     *
     * @param query    the text to search with
     * @param degraded true if the model failed or returned nothing usable, so {@code query} is the original question
     */
    public record Rewrite(String query, boolean degraded) {
    }

    /** Rewrites the question; falls back to the original question if the model fails or returns nothing usable. */
    public Rewrite rewrite(String question) {
        try {
            String rewritten = clean(llmClient.complete(
                    List.of(ChatMessage.system(SYSTEM_PROMPT), ChatMessage.user(question))));
            return rewritten.isEmpty() ? new Rewrite(question, true) : new Rewrite(rewritten, false);
        } catch (ModelApiException e) {
            // Rewriting only improves recall; the original question is still a valid query.
            log.warn("Query rewrite failed, searching with the original question: {}", e.getMessage());
            return new Rewrite(question, true);
        }
    }

    /** Takes the first non-blank line of the model reply and limits its length; empty if nothing usable. */
    static String clean(String modelReply) {
        for (String line : modelReply.split("\\R")) {
            String candidate = line.strip();
            if (!candidate.isEmpty()) {
                candidate = candidate.replaceAll("^[\"'`]+|[\"'`]+$", "").strip();
                return candidate.length() > MAX_QUERY_CHARS ? candidate.substring(0, MAX_QUERY_CHARS) : candidate;
            }
        }
        return "";
    }
}
