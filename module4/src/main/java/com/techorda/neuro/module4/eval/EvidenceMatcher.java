package com.techorda.neuro.module4.eval;

import java.util.Locale;

/** Decides whether a chunk of text contains an evidence string, ignoring case, Markdown emphasis and line breaks. */
final class EvidenceMatcher {

    private EvidenceMatcher() {
    }

    /** True if {@code chunkText} contains {@code evidence} after normalising both. */
    static boolean contains(String chunkText, String evidence) {
        return normalize(chunkText).contains(normalize(evidence));
    }

    static String normalize(String text) {
        return text.replace("*", "").replace("`", "").replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
    }
}
