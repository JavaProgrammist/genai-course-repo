package com.techorda.neuro.module3.llm;

import java.time.Duration;

/** What is needed to call one remote model. */
public interface ModelConnection {

    /** API flavour, which decides the URL layout and the authentication header. */
    ApiProvider provider();

    /** Root URL of the API, for example the Gemini API address. */
    String baseUrl();

    /** Secret key; may be blank when not configured. Must never be logged. */
    String apiKey();

    /** Model name (deployment name for the Azure style). */
    String model();

    /** {@code api-version} query parameter for the Azure style; may be blank. */
    String apiVersion();

    /** How long to wait for a response from the model. */
    Duration timeout();
}
