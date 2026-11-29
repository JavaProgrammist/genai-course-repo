package com.techorda.neuro.module3.ingestion;

import java.time.LocalDate;
import java.util.List;

/** One source file of the dataset: metadata from the YAML front matter plus the Markdown body. */
public record SourceDocument(
        String id,
        String title,
        String category,
        String owner,
        String version,
        LocalDate updated,
        List<String> tags,
        String sourcePath,
        String body,
        String contentHash) {
}
