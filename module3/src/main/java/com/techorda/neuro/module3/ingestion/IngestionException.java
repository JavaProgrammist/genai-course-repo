package com.techorda.neuro.module3.ingestion;

/** Ingestion cannot run: the dataset folder is missing, empty or inconsistent, or another run is active. */
public class IngestionException extends RuntimeException {

    public IngestionException(String message) {
        super(message);
    }

    public IngestionException(String message, Throwable cause) {
        super(message, cause);
    }
}
