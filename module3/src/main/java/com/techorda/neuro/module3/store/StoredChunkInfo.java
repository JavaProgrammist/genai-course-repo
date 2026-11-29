package com.techorda.neuro.module3.store;

/** What is already stored for a chunk; lets ingestion skip unchanged chunks instead of re-embedding them. */
public record StoredChunkInfo(String contentHash, String embeddingModel) {
}
