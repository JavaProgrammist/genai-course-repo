package com.techorda.neuro.module3.rag;

import java.util.List;

/**
 * Result of one question.
 *
 * @param searchQuery    the text used for retrieval (the rewritten query, or the question itself)
 * @param baselineAnswer answer of the plain model without documents; null unless a comparison was requested
 */
public record RagAnswer(
        String question,
        String searchQuery,
        String answer,
        String baselineAnswer,
        List<SourceReference> sources,
        long retrievalMs,
        long generationMs,
        String chatModel,
        String embeddingModel) {
}
