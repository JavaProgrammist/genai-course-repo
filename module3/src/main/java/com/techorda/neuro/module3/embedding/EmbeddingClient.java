package com.techorda.neuro.module3.embedding;

import com.techorda.neuro.module3.llm.ModelApiException;
import java.util.List;

/** Converts text into searchable vectors. */
public interface EmbeddingClient {

    /** Name of the embedding model; stored with every vector so a model change triggers re-indexing. */
    String modelName();

    /** Size of the produced vectors. */
    int dimensions();

    /**
     * Embeds many texts.
     *
     * @param texts the texts to convert
     * @return one vector per input text, in the same order
     * @throws ModelApiException if the call fails or the response is malformed
     */
    List<float[]> embedAll(List<String> texts);

    /** Embeds a single text (for example, a user question). */
    default float[] embed(String text) {
        return embedAll(List.of(text)).get(0);
    }
}
