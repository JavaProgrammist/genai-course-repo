package com.techorda.neuro.module3.ingestion;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * Parses a Markdown file that starts with a YAML front matter block:
 * <pre>
 * ---
 * id: deployment-process
 * title: Deployment Process
 * category: process
 * ---
 * # Body...
 * </pre>
 * Required keys: {@code id}, {@code title}, {@code category}. Optional: {@code owner}, {@code version},
 * {@code updated} (ISO date), {@code tags} (list).
 */
@Component
public class MarkdownDocumentParser {

    private static final String FRONT_MATTER_DELIMITER = "---";

    /**
     * Reads the front matter and the body of one Markdown file.
     *
     * @param sourcePath path shown in error messages and stored with the document (relative to the dataset folder)
     * @param text       full file content; Windows line endings and a BOM are tolerated
     * @return the document with its metadata, body and content hash
     * @throws DocumentFormatException if the front matter is missing, not closed, invalid, lacks a required key,
     *                                 or the body is empty
     */
    public SourceDocument parse(String sourcePath, String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        if (normalized.startsWith("﻿")) {
            normalized = normalized.substring(1);
        }
        String[] lines = normalized.split("\n", -1);
        if (lines.length == 0 || !lines[0].strip().equals(FRONT_MATTER_DELIMITER)) {
            throw new DocumentFormatException(sourcePath + ": the file must start with a '---' front matter block");
        }
        int end = findClosingDelimiter(lines);
        if (end < 0) {
            throw new DocumentFormatException(sourcePath + ": front matter is not closed with '---'");
        }
        Map<String, Object> meta = readYaml(sourcePath, String.join("\n", List.of(lines).subList(1, end)));
        String body = String.join("\n", List.of(lines).subList(end + 1, lines.length)).strip();
        if (body.isEmpty()) {
            throw new DocumentFormatException(sourcePath + ": the document has no content");
        }
        return new SourceDocument(
                requiredText(sourcePath, meta, "id"),
                requiredText(sourcePath, meta, "title"),
                requiredText(sourcePath, meta, "category"),
                optionalText(meta, "owner"),
                optionalText(meta, "version"),
                toDate(sourcePath, meta.get("updated")),
                toTags(meta.get("tags")),
                sourcePath,
                body,
                Hashing.sha256(normalized));
    }

    /** Index of the line that closes the front matter, or {@code -1} if there is none (line 0 is the opening one). */
    private static int findClosingDelimiter(String[] lines) {
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].strip().equals(FRONT_MATTER_DELIMITER)) {
                return i;
            }
        }
        return -1;
    }

    /** Parses the front matter with SnakeYAML's {@code SafeConstructor}, so a file cannot instantiate arbitrary classes. */
    private static Map<String, Object> readYaml(String sourcePath, String yamlText) {
        try {
            Object parsed = new Yaml(new SafeConstructor(new LoaderOptions())).load(yamlText);
            if (!(parsed instanceof Map<?, ?> map)) {
                throw new DocumentFormatException(sourcePath + ": front matter must be a YAML mapping");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> result = (Map<String, Object>) map;
            return result;
        } catch (YAMLException e) {
            throw new DocumentFormatException(sourcePath + ": invalid YAML front matter: " + e.getMessage(), e);
        }
    }

    /** Text value of a key that must be present and not blank. */
    private static String requiredText(String sourcePath, Map<String, Object> meta, String key) {
        String value = optionalText(meta, key);
        if (!StringUtils.hasText(value)) {
            throw new DocumentFormatException(sourcePath + ": front matter key '" + key + "' is required");
        }
        return value;
    }

    /** Trimmed text value of a key, or {@code null}; non-string YAML values (numbers, dates) are converted. */
    private static String optionalText(Map<String, Object> meta, String key) {
        Object value = meta.get(key);
        return value == null ? null : value.toString().strip();
    }

    /** Converts the {@code updated} value (a YAML date or an ISO string) to a date; {@code null} stays {@code null}. */
    private static LocalDate toDate(String sourcePath, Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Date date) {
            // SnakeYAML turns an unquoted ISO date into a java.util.Date at UTC midnight.
            return date.toInstant().atOffset(ZoneOffset.UTC).toLocalDate();
        }
        try {
            return LocalDate.parse(value.toString().strip());
        } catch (RuntimeException e) {
            throw new DocumentFormatException(sourcePath + ": 'updated' must be an ISO date (yyyy-MM-dd)", e);
        }
    }

    /** Non-blank tags of a YAML list; any other value gives an empty list. */
    private static List<String> toTags(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(Object::toString).map(String::strip).filter(StringUtils::hasText).toList();
        }
        return List.of();
    }
}
