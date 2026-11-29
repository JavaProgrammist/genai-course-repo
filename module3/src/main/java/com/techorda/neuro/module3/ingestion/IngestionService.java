package com.techorda.neuro.module3.ingestion;

import com.techorda.neuro.module3.config.RagProperties;
import com.techorda.neuro.module3.embedding.EmbeddingClient;
import com.techorda.neuro.module3.store.KnowledgeBaseRepository;
import com.techorda.neuro.module3.store.StoredChunkInfo;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Loads the dataset: reads Markdown files, splits them into chunks, creates embeddings and stores
 * everything in the database. The run is idempotent: unchanged chunks (same text, same embedding model)
 * are not embedded again, chunks and documents that disappeared from the files are removed.
 */
@Service
public class IngestionService {

    private static final String MARKDOWN_EXTENSION = ".md";
    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final Path dataRoot;
    private final MarkdownDocumentParser parser;
    private final MarkdownChunker chunker;
    private final EmbeddingClient embeddingClient;
    private final KnowledgeBaseRepository repository;
    private final TransactionOperations transactions;
    private final AtomicBoolean running = new AtomicBoolean(false);

    /** @param transactions makes the database writes of one document atomic */
    public IngestionService(RagProperties properties, MarkdownDocumentParser parser, MarkdownChunker chunker,
                            EmbeddingClient embeddingClient, KnowledgeBaseRepository repository,
                            TransactionOperations transactions) {
        this.dataRoot = Path.of(properties.ingestion().dataPath());
        this.parser = parser;
        this.chunker = chunker;
        this.embeddingClient = embeddingClient;
        this.repository = repository;
        this.transactions = transactions;
    }

    /**
     * Indexes the whole dataset folder: loads and validates all files first, then indexes document by document
     * and finally removes documents that no longer exist in the folder. Only one run at a time is allowed.
     *
     * @return counts of documents and chunks, how many chunks were embedded, how many were skipped as unchanged
     * @throws IngestionException if the dataset is unusable or another run is in progress
     */
    public IngestionResult ingest() {
        if (!running.compareAndSet(false, true)) {
            throw new IngestionException("Ingestion is already running");
        }
        long started = System.nanoTime();
        try {
            List<SourceDocument> documents = loadDocuments();
            int chunks = 0;
            int embedded = 0;
            for (SourceDocument document : documents) {
                DocumentOutcome outcome = ingestDocument(document);
                chunks += outcome.chunks();
                embedded += outcome.embedded();
            }
            Set<String> ids = new HashSet<>();
            documents.forEach(document -> ids.add(document.id()));
            int removed = repository.deleteDocumentsExcept(ids);

            long durationMs = (System.nanoTime() - started) / 1_000_000;
            log.info("Ingestion finished: documents={}, chunks={}, embedded={}, removedDocuments={}, durationMs={}",
                    documents.size(), chunks, embedded, removed, durationMs);
            return new IngestionResult(documents.size(), chunks, embedded, chunks - embedded, removed, durationMs);
        } finally {
            running.set(false);
        }
    }

    /** Result of indexing one document: all its chunks and how many of them needed a new embedding. */
    private record DocumentOutcome(int chunks, int embedded) {
    }

    /**
     * Chunks one document, embeds only the new or changed chunks and writes them in one transaction.
     * Stale chunks of the document (for example after it became shorter) are deleted.
     */
    private DocumentOutcome ingestDocument(SourceDocument document) {
        List<DocumentChunk> chunks = chunker.chunk(document);
        if (chunks.isEmpty()) {
            throw new IngestionException(document.sourcePath() + ": the document produced no chunks");
        }
        Map<String, StoredChunkInfo> stored = repository.findChunks(document.id());
        String model = embeddingClient.modelName();
        List<DocumentChunk> changed = chunks.stream()
                .filter(chunk -> isChanged(chunk, stored.get(chunk.id()), model))
                .toList();

        // The network call is made outside the database transaction.
        List<float[]> vectors = changed.isEmpty()
                ? List.of()
                : embeddingClient.embedAll(changed.stream().map(DocumentChunk::searchableText).toList());

        transactions.executeWithoutResult(status -> {
            repository.upsertDocument(document);
            for (int i = 0; i < changed.size(); i++) {
                repository.upsertChunk(changed.get(i), vectors.get(i), model);
            }
            repository.deleteChunksExcept(document.id(), chunks.stream().map(DocumentChunk::id).toList());
        });
        log.info("Indexed document id={}: chunks={}, embedded={}", document.id(), chunks.size(), changed.size());
        return new DocumentOutcome(chunks.size(), changed.size());
    }

    /** A chunk needs a new embedding if it is new, its text changed, or it was embedded by another model. */
    private static boolean isChanged(DocumentChunk chunk, StoredChunkInfo stored, String embeddingModel) {
        return stored == null
                || !stored.contentHash().equals(chunk.contentHash())
                || !stored.embeddingModel().equals(embeddingModel);
    }

    /**
     * Finds and parses all {@code .md} files under the dataset folder (sorted, so runs are reproducible).
     *
     * @throws IngestionException if the folder is missing, contains no Markdown files, or two files share an id
     */
    private List<SourceDocument> loadDocuments() {
        if (!Files.isDirectory(dataRoot)) {
            throw new IngestionException("Dataset folder not found: " + dataRoot.toAbsolutePath()
                    + " (run the application from the module3 directory or set rag.ingestion.data-path)");
        }
        List<Path> files;
        try (Stream<Path> walk = Files.walk(dataRoot)) {
            files = walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(MARKDOWN_EXTENSION))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list dataset folder " + dataRoot, e);
        }
        if (files.isEmpty()) {
            // Refuse to continue: an empty dataset would delete everything already indexed.
            throw new IngestionException("No " + MARKDOWN_EXTENSION + " files found in " + dataRoot.toAbsolutePath());
        }

        List<SourceDocument> documents = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Path file : files) {
            SourceDocument document = parser.parse(relativePath(file), readText(file));
            if (!ids.add(document.id())) {
                throw new IngestionException("Duplicate document id '" + document.id() + "' in " + file);
            }
            documents.add(document);
        }
        return documents;
    }

    /** File path relative to the dataset folder, with {@code /} separators on every operating system. */
    private String relativePath(Path file) {
        return dataRoot.relativize(file).toString().replace('\\', '/');
    }

    /** Reads a file as UTF-8 text. */
    private static String readText(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }
}
