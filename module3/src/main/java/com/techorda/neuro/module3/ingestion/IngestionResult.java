package com.techorda.neuro.module3.ingestion;

/** Outcome of one ingestion run. */
public record IngestionResult(
        int documents,
        int chunks,
        int chunksEmbedded,
        int chunksUnchanged,
        int documentsRemoved,
        long durationMs) {
}
