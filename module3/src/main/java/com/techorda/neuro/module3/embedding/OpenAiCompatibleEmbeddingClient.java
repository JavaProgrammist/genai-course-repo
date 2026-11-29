package com.techorda.neuro.module3.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.techorda.neuro.module3.config.RagProperties;
import com.techorda.neuro.module3.llm.ModelApiCaller;
import com.techorda.neuro.module3.llm.ModelApiException;
import com.techorda.neuro.module3.llm.ModelEndpoint;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** {@link EmbeddingClient} for Gemini, Azure OpenAI and any OpenAI-compatible embeddings API. */
public class OpenAiCompatibleEmbeddingClient implements EmbeddingClient {

    private final ModelEndpoint endpoint;
    private final RagProperties.Embedding settings;
    private final ModelApiCaller caller;

    /**
     * @param settings embedding model connection, vector size and batch size
     * @param caller   HTTP caller that adds retries
     */
    public OpenAiCompatibleEmbeddingClient(RagProperties.Embedding settings, ModelApiCaller caller) {
        this.endpoint = new ModelEndpoint(settings);
        this.settings = settings;
        this.caller = caller;
    }

    @Override
    public String modelName() {
        return endpoint.model();
    }

    @Override
    public int dimensions() {
        return settings.dimensions();
    }

    /** Splits the texts into batches of {@code batchSize} (to respect API limits) and embeds them one batch at a time. */
    @Override
    public List<float[]> embedAll(List<String> texts) {
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += settings.batchSize()) {
            int to = Math.min(from + settings.batchSize(), texts.size());
            vectors.addAll(embedBatch(texts.subList(from, to)));
        }
        return vectors;
    }

    /**
     * One {@code embeddings} request. Validates the response (count, index, vector size) and puts the vectors
     * in the order of the input, because the API is allowed to return them in any order. If items carry no
     * {@code index}, their position in the response is used.
     */
    private List<float[]> embedBatch(List<String> batch) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", settings.model());
        body.put("input", batch);
        body.put("dimensions", settings.dimensions());

        JsonNode data = caller.post(endpoint, ModelEndpoint.OPERATION_EMBEDDINGS, body).path("data");
        if (!data.isArray() || data.size() != batch.size()) {
            throw new ModelApiException("Embedding model '" + endpoint.model() + "' returned "
                    + (data.isArray() ? data.size() : 0) + " vectors for " + batch.size() + " inputs");
        }
        float[][] ordered = new float[batch.size()][];
        for (int position = 0; position < data.size(); position++) {
            JsonNode item = data.get(position);
            // Some providers (for example Gemini) omit "index"; their items are then in input order.
            int index = item.has("index") ? item.path("index").asInt(-1) : position;
            if (index < 0 || index >= ordered.length || ordered[index] != null) {
                throw new ModelApiException("Embedding response has an invalid or duplicate index: " + index);
            }
            ordered[index] = toVector(item.path("embedding"));
        }
        return List.of(ordered);
    }

    /** Converts a JSON array of numbers to a float vector; rejects a wrong size, which would break the DB column. */
    private float[] toVector(JsonNode embedding) {
        if (!embedding.isArray() || embedding.size() != settings.dimensions()) {
            throw new ModelApiException("Embedding model '" + endpoint.model() + "' returned a vector of size "
                    + embedding.size() + ", expected " + settings.dimensions()
                    + " (check rag.embedding.dimensions)");
        }
        float[] vector = new float[embedding.size()];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) embedding.get(i).asDouble();
        }
        return vector;
    }
}
