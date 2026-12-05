package com.techorda.neuro.module4.store;

/**
 * A chunk returned by one search, with the document metadata needed to cite it.
 *
 * @param score similarity (vector search, 0..1, higher is better) or text rank (keyword search)
 */
public record ChunkHit(
        String chunkId,
        String documentId,
        String documentTitle,
        String category,
        String version,
        String headingPath,
        String content,
        double score) {
}
