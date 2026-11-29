package com.techorda.neuro.module3.ingestion;

import com.techorda.neuro.module3.config.RagProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Splits a Markdown document into chunks that follow its structure:
 * <ul>
 *   <li>a chunk never crosses a heading, and carries the heading breadcrumb ({@link DocumentChunk#headingPath()});</li>
 *   <li>paragraphs and fenced code blocks are kept whole where possible;</li>
 *   <li>an over-long paragraph is split on sentence boundaries (code: on lines);</li>
 *   <li>inside a section, a short last paragraph is repeated at the start of the next chunk (overlap).</li>
 * </ul>
 */
@Component
public class MarkdownChunker {

    // Optional closing hashes ("## Title ##") are removed only when separated by a space, so "C#" stays intact.
    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.+?)(?:\\s+#+)?\\s*$");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?])\\s+");
    private static final String FENCE = "```";
    private static final String ALT_FENCE = "~~~";
    private static final String UNIT_SEPARATOR = "\n\n";
    private static final String PATH_SEPARATOR = " > ";
    private static final int MAX_HEADING_LEVEL = 6;

    private final int maxChars;
    private final int overlapChars;

    /** Constructor used by Spring: reads the chunk limits from the application settings. */
    @Autowired
    public MarkdownChunker(RagProperties properties) {
        this(properties.chunking());
    }

    /** @param settings maximum chunk size and overlap, in characters */
    public MarkdownChunker(RagProperties.Chunking settings) {
        this.maxChars = settings.maxChars();
        this.overlapChars = settings.overlapChars();
    }

    /**
     * Splits the document body into chunks in document order. Chunk ids look like {@code documentId#ordinal}
     * and stay stable while the text before the chunk does not change.
     *
     * @return the chunks, each at most {@code maxChars} long (not counting the heading breadcrumb)
     */
    public List<DocumentChunk> chunk(SourceDocument document) {
        List<DocumentChunk> chunks = new ArrayList<>();
        for (Section section : splitIntoSections(document)) {
            for (String text : pack(section.units())) {
                int ordinal = chunks.size();
                chunks.add(new DocumentChunk(document.id() + "#" + ordinal, document.id(), ordinal,
                        section.path(), text));
            }
        }
        return chunks;
    }

    /** Text under one heading: its breadcrumb and its units (paragraphs or whole code blocks). */
    private record Section(String path, List<String> units) {
    }

    /**
     * Walks the body line by line and groups it into sections. Lines inside a code fence are never treated as
     * headings or paragraph breaks, so code stays in one piece.
     */
    private List<Section> splitIntoSections(SourceDocument document) {
        List<Section> sections = new ArrayList<>();
        String[] headings = new String[MAX_HEADING_LEVEL + 1];
        String path = document.title();
        List<String> units = new ArrayList<>();
        List<String> paragraph = new ArrayList<>();
        boolean inFence = false;

        for (String line : document.body().split("\n")) {
            String trimmed = line.strip();
            if (trimmed.startsWith(FENCE) || trimmed.startsWith(ALT_FENCE)) {
                inFence = !inFence;
                paragraph.add(line);
                continue;
            }
            if (inFence) {
                paragraph.add(line);
                continue;
            }
            Matcher heading = HEADING.matcher(trimmed);
            if (heading.matches()) {
                flushParagraph(paragraph, units);
                if (!units.isEmpty()) {
                    sections.add(new Section(path, units));
                    units = new ArrayList<>();
                }
                int level = heading.group(1).length();
                headings[level] = heading.group(2);
                for (int deeper = level + 1; deeper <= MAX_HEADING_LEVEL; deeper++) {
                    headings[deeper] = null;
                }
                path = buildPath(document.title(), headings);
            } else if (trimmed.isEmpty()) {
                flushParagraph(paragraph, units);
            } else {
                paragraph.add(line);
            }
        }
        flushParagraph(paragraph, units);
        if (!units.isEmpty()) {
            sections.add(new Section(path, units));
        }
        return sections;
    }

    /** Moves the collected lines into {@code units} as one paragraph and clears the buffer. */
    private static void flushParagraph(List<String> paragraph, List<String> units) {
        if (!paragraph.isEmpty()) {
            units.add(String.join("\n", paragraph).strip());
            paragraph.clear();
        }
    }

    /**
     * Builds a breadcrumb such as {@code Title > Section > Subsection} from the current headings.
     * A top-level heading equal to the title is skipped to avoid "Title > Title".
     */
    private static String buildPath(String title, String[] headings) {
        StringBuilder path = new StringBuilder(title);
        for (int level = 1; level <= MAX_HEADING_LEVEL; level++) {
            String heading = headings[level];
            boolean repeatsTitle = level == 1 && title.equalsIgnoreCase(heading);
            if (heading != null && !repeatsTitle) {
                path.append(PATH_SEPARATOR).append(heading);
            }
        }
        return path.toString();
    }

    /**
     * Greedily joins the units of one section into chunks of at most {@code maxChars}. When a new chunk starts,
     * the previous unit is repeated at its start if it is short enough (overlap keeps context across the boundary).
     */
    private List<String> pack(List<String> units) {
        List<String> pieces = new ArrayList<>();
        for (String unit : units) {
            if (unit.length() <= maxChars) {
                pieces.add(unit);
            } else {
                pieces.addAll(splitOversized(unit));
            }
        }

        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        String previous = null;
        for (String piece : pieces) {
            if (!current.isEmpty() && current.length() + UNIT_SEPARATOR.length() + piece.length() > maxChars) {
                chunks.add(current.toString());
                current = new StringBuilder();
                if (previous != null && previous.length() <= overlapChars
                        && previous.length() + UNIT_SEPARATOR.length() + piece.length() <= maxChars) {
                    current.append(previous);
                }
            }
            if (!current.isEmpty()) {
                current.append(UNIT_SEPARATOR);
            }
            current.append(piece);
            previous = piece;
        }
        if (!current.isEmpty()) {
            chunks.add(current.toString());
        }
        return chunks;
    }

    /** Splits a paragraph that is longer than the limit: sentences for text, lines for code. */
    private List<String> splitOversized(String unit) {
        boolean code = unit.contains(FENCE) || unit.contains(ALT_FENCE);
        String[] parts = code ? unit.split("\n") : SENTENCE_END.split(unit);
        String joiner = code ? "\n" : " ";

        List<String> segments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String part : parts) {
            for (String piece : hardCut(part)) {
                if (!current.isEmpty() && current.length() + joiner.length() + piece.length() > maxChars) {
                    segments.add(current.toString());
                    current = new StringBuilder();
                }
                if (!current.isEmpty()) {
                    current.append(joiner);
                }
                current.append(piece);
            }
        }
        if (!current.isEmpty()) {
            segments.add(current.toString());
        }
        return segments;
    }

    /** Last resort for a single sentence or code line that alone exceeds the limit. */
    private List<String> hardCut(String text) {
        if (text.length() <= maxChars) {
            return List.of(text);
        }
        List<String> parts = new ArrayList<>();
        for (int from = 0; from < text.length(); from += maxChars) {
            parts.add(text.substring(from, Math.min(from + maxChars, text.length())));
        }
        return parts;
    }
}
