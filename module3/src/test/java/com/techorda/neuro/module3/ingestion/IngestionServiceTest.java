package com.techorda.neuro.module3.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.techorda.neuro.module3.config.RagProperties;
import com.techorda.neuro.module3.support.HashingEmbeddingClient;
import com.techorda.neuro.module3.support.InMemoryKnowledgeBase;
import com.techorda.neuro.module3.support.TestSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionOperations;

class IngestionServiceTest {

    @TempDir
    Path dataDir;

    private InMemoryKnowledgeBase repository;
    private HashingEmbeddingClient embeddings;

    @BeforeEach
    void setUp() {
        repository = new InMemoryKnowledgeBase();
        embeddings = new HashingEmbeddingClient("model-v1");
    }

    private IngestionService service(HashingEmbeddingClient embeddingClient) {
        return service(embeddingClient, dataDir);
    }

    private IngestionService service(HashingEmbeddingClient embeddingClient, Path folder) {
        RagProperties properties = TestSettings.properties(false, folder.toString());
        return new IngestionService(properties, new MarkdownDocumentParser(),
                new MarkdownChunker(properties.chunking()), embeddingClient, repository,
                TransactionOperations.withoutTransaction());
    }

    private void write(String fileName, String id, String body) throws IOException {
        Files.writeString(dataDir.resolve(fileName),
                "---\nid: " + id + "\ntitle: Title " + id + "\ncategory: process\n---\n" + body + "\n");
    }

    @Test
    void ingest_firstRun_embedsEveryChunkAndStoresDocuments() throws IOException {
        write("a.md", "doc-a", "## One\n\nFirst section.\n\n## Two\n\nSecond section.");
        write("b.md", "doc-b", "Only text.");

        IngestionResult result = service(embeddings).ingest();

        assertThat(result.documents()).isEqualTo(2);
        assertThat(result.chunks()).isEqualTo(3);
        assertThat(result.chunksEmbedded()).isEqualTo(3);
        assertThat(result.chunksUnchanged()).isZero();
        assertThat(repository.countDocuments()).isEqualTo(2);
        assertThat(repository.countChunks()).isEqualTo(3);
    }

    @Test
    void ingest_secondRunWithoutChanges_embedsNothing() throws IOException {
        write("a.md", "doc-a", "## One\n\nFirst section.");
        service(embeddings).ingest();
        int embeddedBefore = embeddings.embeddedTexts();

        IngestionResult second = service(embeddings).ingest();

        assertThat(second.chunksEmbedded()).isZero();
        assertThat(second.chunksUnchanged()).isEqualTo(1);
        assertThat(embeddings.embeddedTexts()).isEqualTo(embeddedBefore);
        assertThat(repository.countChunks()).isEqualTo(1);
    }

    @Test
    void ingest_changedSection_reEmbedsOnlyTheChangedChunk() throws IOException {
        write("a.md", "doc-a", "## One\n\nFirst section.\n\n## Two\n\nSecond section.");
        service(embeddings).ingest();

        write("a.md", "doc-a", "## One\n\nFirst section.\n\n## Two\n\nSecond section was edited.");
        IngestionResult result = service(embeddings).ingest();

        assertThat(result.chunksEmbedded()).isEqualTo(1);
        assertThat(result.chunksUnchanged()).isEqualTo(1);
    }

    @Test
    void ingest_embeddingModelChanged_reEmbedsEverything() throws IOException {
        write("a.md", "doc-a", "## One\n\nFirst section.\n\n## Two\n\nSecond section.");
        service(embeddings).ingest();

        IngestionResult result = service(new HashingEmbeddingClient("model-v2")).ingest();

        assertThat(result.chunksEmbedded()).isEqualTo(2);
    }

    @Test
    void ingest_removedSectionAndRemovedFile_areDeletedFromTheStore() throws IOException {
        write("a.md", "doc-a", "## One\n\nFirst section.\n\n## Two\n\nSecond section.");
        write("b.md", "doc-b", "Other document.");
        service(embeddings).ingest();

        write("a.md", "doc-a", "## One\n\nFirst section.");
        Files.delete(dataDir.resolve("b.md"));
        IngestionResult result = service(embeddings).ingest();

        assertThat(result.documentsRemoved()).isEqualTo(1);
        assertThat(repository.countDocuments()).isEqualTo(1);
        assertThat(repository.countChunks()).isEqualTo(1);
    }

    @Test
    void ingest_emptyFolder_isRejectedAndKeepsExistingData() throws IOException {
        write("a.md", "doc-a", "Text.");
        service(embeddings).ingest();
        Files.delete(dataDir.resolve("a.md"));

        assertThatThrownBy(() -> service(embeddings).ingest())
                .isInstanceOf(IngestionException.class)
                .hasMessageContaining("No .md files");
        assertThat(repository.countDocuments()).isEqualTo(1);
    }

    @Test
    void ingest_missingFolder_isRejected() {
        assertThatThrownBy(() -> service(embeddings, dataDir.resolve("does-not-exist")).ingest())
                .isInstanceOf(IngestionException.class)
                .hasMessageContaining("not found");
    }

    @Test
    void ingest_duplicateDocumentId_isRejected() throws IOException {
        write("a.md", "same-id", "Text A.");
        write("b.md", "same-id", "Text B.");

        assertThatThrownBy(() -> service(embeddings).ingest())
                .isInstanceOf(IngestionException.class)
                .hasMessageContaining("Duplicate document id 'same-id'");
    }

    @Test
    void ingest_malformedFile_isRejectedBeforeAnythingIsStored() throws IOException {
        write("a.md", "doc-a", "Text.");
        Files.writeString(dataDir.resolve("broken.md"), "no front matter here");

        assertThatThrownBy(() -> service(embeddings).ingest())
                .isInstanceOf(DocumentFormatException.class)
                .hasMessageContaining("broken.md");
        assertThat(repository.countDocuments()).isZero();
    }
}
