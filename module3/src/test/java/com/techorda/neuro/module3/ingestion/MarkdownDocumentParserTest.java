package com.techorda.neuro.module3.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class MarkdownDocumentParserTest {

    private final MarkdownDocumentParser parser = new MarkdownDocumentParser();

    private static final String VALID = """
            ---
            id: on-call
            title: On-Call Policy
            category: process
            owner: Reliability Team
            version: "2.10"
            updated: 2026-02-10
            tags: [on-call, rotation]
            ---

            # On-Call Policy

            Shifts start on Tuesday.
            """;

    @Test
    void parse_validFile_readsMetadataAndBody() {
        SourceDocument document = parser.parse("process/on-call.md", VALID);

        assertThat(document.id()).isEqualTo("on-call");
        assertThat(document.title()).isEqualTo("On-Call Policy");
        assertThat(document.category()).isEqualTo("process");
        assertThat(document.owner()).isEqualTo("Reliability Team");
        assertThat(document.version()).isEqualTo("2.10");
        assertThat(document.updated()).isEqualTo(LocalDate.of(2026, 2, 10));
        assertThat(document.tags()).containsExactly("on-call", "rotation");
        assertThat(document.sourcePath()).isEqualTo("process/on-call.md");
        assertThat(document.body()).startsWith("# On-Call Policy").endsWith("Shifts start on Tuesday.");
        assertThat(document.contentHash()).hasSize(64);
    }

    @Test
    void parse_windowsLineEndings_givesSameResult() {
        SourceDocument unix = parser.parse("a.md", VALID);
        SourceDocument windows = parser.parse("a.md", VALID.replace("\n", "\r\n"));

        assertThat(windows.body()).isEqualTo(unix.body());
        assertThat(windows.contentHash()).isEqualTo(unix.contentHash());
    }

    @Test
    void parse_optionalKeysMissing_usesDefaults() {
        SourceDocument document = parser.parse("a.md", "---\nid: a\ntitle: A\ncategory: c\n---\nText.");

        assertThat(document.owner()).isNull();
        assertThat(document.version()).isNull();
        assertThat(document.updated()).isNull();
        assertThat(document.tags()).isEmpty();
    }

    @Test
    void parse_noFrontMatter_throws() {
        assertThatThrownBy(() -> parser.parse("a.md", "# Just text"))
                .isInstanceOf(DocumentFormatException.class)
                .hasMessageContaining("a.md")
                .hasMessageContaining("front matter");
    }

    @Test
    void parse_unclosedFrontMatter_throws() {
        assertThatThrownBy(() -> parser.parse("a.md", "---\nid: a\ntitle: A\n"))
                .isInstanceOf(DocumentFormatException.class)
                .hasMessageContaining("not closed");
    }

    @Test
    void parse_missingRequiredKey_namesTheKey() {
        assertThatThrownBy(() -> parser.parse("a.md", "---\nid: a\ntitle: A\n---\nText."))
                .isInstanceOf(DocumentFormatException.class)
                .hasMessageContaining("'category'");
    }

    @Test
    void parse_invalidDate_throws() {
        String text = "---\nid: a\ntitle: A\ncategory: c\nupdated: yesterday\n---\nText.";

        assertThatThrownBy(() -> parser.parse("a.md", text))
                .isInstanceOf(DocumentFormatException.class)
                .hasMessageContaining("'updated'");
    }

    @Test
    void parse_emptyBody_throws() {
        assertThatThrownBy(() -> parser.parse("a.md", "---\nid: a\ntitle: A\ncategory: c\n---\n  \n"))
                .isInstanceOf(DocumentFormatException.class)
                .hasMessageContaining("no content");
    }

    @Test
    void parse_invalidYaml_throwsFormatException() {
        assertThatThrownBy(() -> parser.parse("a.md", "---\nid: [unclosed\n---\nText."))
                .isInstanceOf(DocumentFormatException.class)
                .hasMessageContaining("invalid YAML");
    }
}
