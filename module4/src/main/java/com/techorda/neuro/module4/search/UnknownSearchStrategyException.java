package com.techorda.neuro.module4.search;

/** A search strategy was requested by a name that is not registered. */
public class UnknownSearchStrategyException extends IllegalArgumentException {

    public UnknownSearchStrategyException(String message) {
        super(message);
    }
}
