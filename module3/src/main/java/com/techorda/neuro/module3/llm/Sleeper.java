package com.techorda.neuro.module3.llm;

import java.time.Duration;

/** Pauses the current thread; a seam so retry back-off can be tested without real waiting. */
@FunctionalInterface
public interface Sleeper {

    /** Real implementation; restores the interrupt flag and fails if the thread is interrupted while waiting. */
    Sleeper THREAD_SLEEP =duration -> {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ModelApiException("Interrupted while waiting to retry a model call", e);
        }
    };

    /** Blocks the current thread for the given time. */
    void sleep(Duration duration);
}
