package com.techorda.neuro.module3.llm;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sends JSON requests to a model API. Transient failures (HTTP 429, 5xx, network errors) are retried
 * with exponential back-off; everything else fails fast with a {@link ModelApiException}.
 * Request bodies (prompts, documents) and API keys are never logged.
 */
public class ModelApiCaller {

    static final int MAX_ATTEMPTS = 4;
    static final Duration INITIAL_BACKOFF = Duration.ofSeconds(1);
    private static final int BACKOFF_FACTOR = 2;
    private static final int ERROR_BODY_PREVIEW_CHARS = 300;
    private static final Logger log = LoggerFactory.getLogger(ModelApiCaller.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final RestClient restClient;
    private final Sleeper sleeper;

    /**
     * @param restClient HTTP client with the timeouts already configured
     * @param sleeper    pause between retries (replaced by a no-op in tests)
     */
    public ModelApiCaller(RestClient restClient, Sleeper sleeper) {
        this.restClient = restClient;
        this.sleeper = sleeper;
    }

    /**
     * POSTs {@code body} to the endpoint operation and returns the parsed JSON response.
     * Makes up to {@value #MAX_ATTEMPTS} attempts; the wait between them doubles each time (1 s, 2 s, 4 s).
     *
     * @param endpoint  the model to call (URL and authentication)
     * @param operation the API operation, for example {@link ModelEndpoint#OPERATION_CHAT}
     * @param body      request payload, serialised to JSON
     * @return the parsed JSON response, never {@code null}
     * @throws ModelApiException on a non-retryable HTTP error, when all attempts are used up,
     *                           or when the response body is empty
     */
    public JsonNode post(ModelEndpoint endpoint, String operation, Object body) {
        Duration backoff = INITIAL_BACKOFF;
        for (int attempt = 1; ; attempt++) {
            try {
                return send(endpoint, operation, body);
            } catch (RestClientResponseException e) {
                if (!isRetryable(e.getStatusCode()) || attempt == MAX_ATTEMPTS) {
                    throw new ModelApiException("Model API returned HTTP " + e.getStatusCode().value() + " for "
                            + endpoint + ": " + preview(e.getResponseBodyAsString()), e);
                }
                log.warn("Model API call failed with HTTP {} (attempt {}/{}), retrying in {}",
                        e.getStatusCode().value(), attempt, MAX_ATTEMPTS, backoff);
            } catch (RestClientException e) {
                if (attempt == MAX_ATTEMPTS) {
                    throw new ModelApiException("Model API is unreachable: " + endpoint + " ("
                            + e.getClass().getSimpleName() + ": " + e.getMessage() + ")", e);
                }
                log.warn("Model API call failed with a network error (attempt {}/{}), retrying in {}",
                        attempt, MAX_ATTEMPTS, backoff);
            }
            sleeper.sleep(backoff);
            backoff = backoff.multipliedBy(BACKOFF_FACTOR);
        }
    }

    /**
     * Performs one HTTP attempt without any retry logic. The body is read as text and parsed as JSON here, not by
     * a message converter: some gateways send valid JSON with a {@code text/plain} content type, which a converter
     * would reject.
     */
    private JsonNode send(ModelEndpoint endpoint, String operation, Object body) {
        String response = restClient.post()
                .uri(endpoint.uri(operation))
                .contentType(MediaType.APPLICATION_JSON)
                .headers(endpoint::applyAuth)
                .body(body)
                .retrieve()
                .body(String.class);
        if (response == null || response.isBlank()) {
            throw new ModelApiException("Model API returned an empty response for " + endpoint);
        }
        try {
            return JSON.readTree(response);
        } catch (JsonProcessingException e) {
            throw new ModelApiException("Model API returned a response that is not JSON for " + endpoint + ": "
                    + preview(response), e);
        }
    }

    /** Only rate limiting (429) and server-side errors (5xx) can succeed on a repeat; 4xx errors cannot. */
    private static boolean isRetryable(HttpStatusCode status) {
        return status.value() == 429 || status.is5xxServerError();
    }

    /** Shortens an error body so that a huge response does not flood the exception message. */
    private static String preview(String text) {
        if (text == null || text.length() <= ERROR_BODY_PREVIEW_CHARS) {
            return text;
        }
        return text.substring(0, ERROR_BODY_PREVIEW_CHARS) + "...";
    }
}
