package com.techorda.neuro.module3.llm;

/** A remote model call failed (configuration, network, HTTP error or unexpected response). */
public class ModelApiException extends RuntimeException {

    public ModelApiException(String message) {
        super(message);
    }

    public ModelApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
