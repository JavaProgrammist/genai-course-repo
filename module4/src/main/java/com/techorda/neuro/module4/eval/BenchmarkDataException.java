package com.techorda.neuro.module4.eval;

/** The benchmark cannot be run meaningfully against the current index (its evidence is not indexed). */
public class BenchmarkDataException extends IllegalStateException {

    public BenchmarkDataException(String message) {
        super(message);
    }
}
