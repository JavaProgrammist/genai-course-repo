package com.techorda.neuro.module3.rag;

/**
 * A document chunk used as context, as shown to the user (the {@code [index]} of a citation).
 *
 * @param vectorRank position in the vector search (null if not found by it)
 * @param textRank   position in the keyword search (null if not found by it)
 * @param score      Reciprocal Rank Fusion score
 */
public record SourceReference(
        int index,
        String documentId,
        String documentTitle,
        String headingPath,
        String category,
        String version,
        String content,
        Integer vectorRank,
        Integer textRank,
        double score) {
}
