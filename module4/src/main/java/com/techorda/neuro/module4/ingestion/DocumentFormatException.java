package com.techorda.neuro.module4.ingestion;

/** A dataset file is malformed (missing or invalid front matter). */
public class DocumentFormatException extends RuntimeException {

    public DocumentFormatException(String message) {
        super(message);
    }

    public DocumentFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
