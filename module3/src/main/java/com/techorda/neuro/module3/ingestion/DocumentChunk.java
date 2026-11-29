package com.techorda.neuro.module3.ingestion;

/**
 * A searchable piece of a document.
 *
 * @param headingPath section breadcrumb, e.g. {@code Deployment Process > Production > Approvals};
 *                    it keeps the document structure visible to both the vector and the keyword search
 * @param content     the section text of this chunk
 */
public record DocumentChunk(String id, String documentId, int ordinal, String headingPath, String content) {

    /** Text that is embedded and keyword-indexed: breadcrumb first, so a chunk never loses its context. */
    public String searchableText() {
        return headingPath + "\n" + content;
    }

    /** Hash of {@link #searchableText()}; a different value means the chunk must be embedded again. */
    public String contentHash() {
        return Hashing.sha256(searchableText());
    }
}
