package com.techorda.neuro.module3.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import com.techorda.neuro.module3.config.RagProperties;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarkdownChunkerTest {

    private static final int MAX_CHARS = 200;
    private static final int OVERLAP_CHARS = 60;

    private final MarkdownChunker chunker = new MarkdownChunker(new RagProperties.Chunking(MAX_CHARS, OVERLAP_CHARS));

    private static SourceDocument document(String body) {
        return new SourceDocument("doc", "Deployment Process", "process", null, "1", null, List.of(),
                "doc.md", body, "hash");
    }

    @Test
    void chunk_headings_becomeBreadcrumbAndNeverMix() {
        List<DocumentChunk> chunks = chunker.chunk(document("""
                # Deployment Process

                Intro text.

                ## Approvals

                One approval is needed.

                ### Hotfix

                Needs the on-call lead.

                ## Rollback

                Run the rollback command."""));

        assertThat(chunks).extracting(DocumentChunk::headingPath).containsExactly(
                "Deployment Process",
                "Deployment Process > Approvals",
                "Deployment Process > Approvals > Hotfix",
                "Deployment Process > Rollback");
        assertThat(chunks).extracting(DocumentChunk::content).containsExactly(
                "Intro text.", "One approval is needed.", "Needs the on-call lead.", "Run the rollback command.");
    }

    @Test
    void chunk_ids_areStableAndSequential() {
        List<DocumentChunk> chunks = chunker.chunk(document("## A\n\nOne.\n\n## B\n\nTwo."));

        assertThat(chunks).extracting(DocumentChunk::id).containsExactly("doc#0", "doc#1");
        assertThat(chunks).extracting(DocumentChunk::ordinal).containsExactly(0, 1);
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.documentId()).isEqualTo("doc"));
    }

    @Test
    void chunk_textBeforeFirstHeading_usesDocumentTitleAsPath() {
        List<DocumentChunk> chunks = chunker.chunk(document("Plain text without headings."));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).headingPath()).isEqualTo("Deployment Process");
    }

    @Test
    void chunk_headingWithoutBody_producesNoChunk() {
        List<DocumentChunk> chunks = chunker.chunk(document("## Empty\n\n## Filled\n\nText."));

        assertThat(chunks).extracting(DocumentChunk::headingPath).containsExactly("Deployment Process > Filled");
    }

    @Test
    void chunk_hashInsideCodeFence_isNotAHeading() {
        List<DocumentChunk> chunks = chunker.chunk(document("""
                ## Restart

                Run:

                ```bash
                # restart the deployment

                kubectl rollout restart deployment/api
                ```

                Then wait."""));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).headingPath()).isEqualTo("Deployment Process > Restart");
        assertThat(chunks.get(0).content()).contains("# restart the deployment", "kubectl rollout restart");
    }

    @Test
    void chunk_smallParagraphs_arePackedUpToTheLimit() {
        String paragraph = "Sentence number one is here.";
        List<DocumentChunk> chunks = chunker.chunk(document("## S\n\n" + paragraph + "\n\n" + paragraph));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).content()).isEqualTo(paragraph + "\n\n" + paragraph);
    }

    @Test
    void chunk_longSection_isSplitWithinLimitAndOverlapsSmallTail() {
        String shortTail = "Tail paragraph.";
        String filler = "x".repeat(150);
        List<DocumentChunk> chunks = chunker.chunk(document("## S\n\n" + filler + "\n\n" + shortTail
                + "\n\n" + filler));

        assertThat(chunks).hasSizeGreaterThan(1);
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.content().length()).isLessThanOrEqualTo(MAX_CHARS));
        // The short paragraph that ends chunk N is repeated at the start of chunk N+1 (context overlap).
        assertThat(chunks.get(0).content()).endsWith(shortTail);
        assertThat(chunks.get(1).content()).startsWith(shortTail);
    }

    @Test
    void chunk_oversizedParagraph_isSplitOnSentences() {
        String sentence = "This sentence has exactly fifty characters in it ok.";
        String paragraph = String.join(" ", java.util.Collections.nCopies(8, sentence));
        List<DocumentChunk> chunks = chunker.chunk(document("## S\n\n" + paragraph));

        assertThat(chunks).hasSizeGreaterThan(1);
        assertThat(chunks).allSatisfy(chunk -> {
            assertThat(chunk.content().length()).isLessThanOrEqualTo(MAX_CHARS);
            assertThat(chunk.content()).endsWith("ok.");
        });
    }

    @Test
    void chunk_oversizedCodeBlock_isSplitOnLines() {
        String codeLines = String.join("\n", java.util.Collections.nCopies(12, "kubectl get pods --namespace payments"));
        List<DocumentChunk> chunks = chunker.chunk(document("## Cmds\n\n```bash\n" + codeLines + "\n```"));

        assertThat(chunks).hasSizeGreaterThan(1);
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.content().length()).isLessThanOrEqualTo(MAX_CHARS));
    }

    @Test
    void chunk_singleLineLongerThanLimit_isHardCut() {
        List<DocumentChunk> chunks = chunker.chunk(document("## S\n\n" + "y".repeat(MAX_CHARS * 2 + 10)));

        assertThat(chunks).hasSize(3);
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.content().length()).isLessThanOrEqualTo(MAX_CHARS));
    }

    @Test
    void searchableText_putsBreadcrumbBeforeContent_andHashFollowsIt() {
        DocumentChunk chunk = new DocumentChunk("doc#0", "doc", 0, "Title > Section", "Body.");
        DocumentChunk sameText = new DocumentChunk("other#9", "other", 9, "Title > Section", "Body.");
        DocumentChunk otherPath = new DocumentChunk("doc#0", "doc", 0, "Title > Other", "Body.");

        assertThat(chunk.searchableText()).isEqualTo("Title > Section\nBody.");
        assertThat(chunk.contentHash()).isEqualTo(sameText.contentHash()).isNotEqualTo(otherPath.contentHash());
    }
}
