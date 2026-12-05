package com.techorda.neuro.module4.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.techorda.neuro.module4.config.RagProperties;
import com.techorda.neuro.module4.ingestion.DocumentChunk;
import com.techorda.neuro.module4.ingestion.MarkdownChunker;
import com.techorda.neuro.module4.ingestion.MarkdownDocumentParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Guards the benchmark file itself: a typo in the gold evidence would silently lower every score. */
class BenchmarkDatasetTest {

    private static List<BenchmarkCase> cases;
    private static List<String> chunkTexts;

    @BeforeAll
    static void load() throws IOException {
        cases = new ObjectMapper().readValue(Path.of("data/eval/benchmark.json").toFile(), new TypeReference<>() {
        });
        MarkdownDocumentParser parser = new MarkdownDocumentParser();
        MarkdownChunker chunker = new MarkdownChunker(new RagProperties.Chunking(900, 150)); // production defaults
        try (Stream<Path> files = Files.list(Path.of("data/handbook"))) {
            chunkTexts = files.filter(path -> path.toString().endsWith(".md")).flatMap(path -> {
                try {
                    var document = parser.parse(path.toString(), Files.readString(path));
                    return chunker.chunk(document).stream().map(DocumentChunk::content);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }).toList();
        }
    }

    @Test
    void ids_areUnique() {
        assertThat(cases).extracting(BenchmarkCase::id).doesNotHaveDuplicates();
    }

    @Test
    void hasTheDocumentedQuestionTypes() {
        assertThat(cases).extracting(BenchmarkCase::type).containsOnly(
                "direct", "paraphrase", "russian", "ambiguous", "multi-chunk", "noisy");
        assertThat(cases).hasSizeGreaterThanOrEqualTo(50);
    }

    @Test
    void everyEvidenceStringIsPresentInSomeChunk() {
        List<String> missing = cases.stream()
                .flatMap(c -> c.evidence().stream().filter(evidence ->
                        chunkTexts.stream().noneMatch(text -> EvidenceMatcher.contains(text, evidence)))
                        .map(evidence -> c.id() + ": " + evidence))
                .toList();

        assertThat(missing).isEmpty();
    }
}
