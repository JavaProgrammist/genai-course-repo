package com.techorda.neuro.module3.llm;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriUtils;

/**
 * Builds URLs and authentication headers for one model. The API key is never part of {@link #toString()}.
 */
public final class ModelEndpoint {

    public static final String OPERATION_CHAT = "chat/completions";
    public static final String OPERATION_EMBEDDINGS = "embeddings";

    private static final String AZURE_KEY_HEADER = "api-key";

    private final ApiProvider provider;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final String apiVersion;

    /** Copies the connection settings; the trailing slash of the base URL is removed so URLs join cleanly. */
    public ModelEndpoint(ModelConnection connection) {
        this.provider = connection.provider();
        this.baseUrl = stripTrailingSlashes(connection.baseUrl());
        this.apiKey = connection.apiKey();
        this.model = connection.model();
        this.apiVersion = connection.apiVersion();
    }

    /** Name of the model (for the Azure style it is also the deployment name in the URL). */
    public String model() {
        return model;
    }

    /**
     * URL of an operation such as {@link #OPERATION_CHAT}. Azure OpenAI style:
     * {@code {base}/openai/deployments/{model}/{operation}?api-version=...}; OpenAI style:
     * {@code {base}/{operation}}.
     */
    public URI uri(String operation) {
        if (provider == ApiProvider.AZURE) {
            String version = StringUtils.hasText(apiVersion) ? "?api-version=" + apiVersion : "";
            String deployment = UriUtils.encodePathSegment(model, StandardCharsets.UTF_8);
            return URI.create(baseUrl + "/openai/deployments/" + deployment + "/" + operation + version);
        }
        return URI.create(baseUrl + "/" + operation);
    }

    /**
     * Adds the authentication header: {@code api-key} for the Azure style, {@code Authorization: Bearer} otherwise.
     *
     * @throws ModelApiException when no API key is configured, with a hint on how to set it
     */
    public void applyAuth(HttpHeaders headers) {
        if (!StringUtils.hasText(apiKey)) {
            throw new ModelApiException("API key for model '" + model
                    + "' is not configured: set GEMINI_API_KEY (or RAG_CHAT_API_KEY / RAG_EMBEDDING_API_KEY) in .env");
        }
        if (provider == ApiProvider.AZURE) {
            headers.set(AZURE_KEY_HEADER, apiKey);
        } else {
            headers.setBearerAuth(apiKey);
        }
    }

    /** Describes the endpoint for logs and error messages; deliberately leaves the API key out. */
    @Override
    public String toString() {
        return "ModelEndpoint[provider=" + provider + ", baseUrl=" + baseUrl + ", model=" + model + "]";
    }

    /** Removes all trailing {@code /} characters, so {@code https://host/} and {@code https://host} behave the same. */
    private static String stripTrailingSlashes(String url) {
        int end = url.length();
        while (end > 0 && url.charAt(end - 1) == '/') {
            end--;
        }
        return url.substring(0, end);
    }
}
