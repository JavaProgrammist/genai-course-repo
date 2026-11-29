package com.techorda.neuro.module3.support;

import com.techorda.neuro.module3.embedding.EmbeddingClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic offline "embedding": hashes words into a fixed-size bag-of-words vector (L2-normalised).
 * Texts that share words are close in cosine distance. It is NOT semantic; it only lets tests exercise the
 * whole pipeline (database, vector index, fusion) without a network or an API key.
 */
public class HashingEmbeddingClient implements EmbeddingClient {

    public static final int DIMENSIONS = 256;
    private static final Set<String> STOP_WORDS = Set.of("the", "a", "an", "of", "to", "in", "is", "are", "and",
            "or", "for", "on", "at", "be", "by", "do", "does", "how", "what", "which", "who", "can", "i", "we", "my");

    private final String modelName;
    private int calls;
    private int embeddedTexts;

    public HashingEmbeddingClient(String modelName) {
        this.modelName = modelName;
    }

    @Override
    public String modelName() {
        return modelName;
    }

    @Override
    public int dimensions() {
        return DIMENSIONS;
    }

    @Override
    public List<float[]> embedAll(List<String> texts) {
        calls++;
        embeddedTexts += texts.size();
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (String text : texts) {
            vectors.add(embedText(text));
        }
        return vectors;
    }

    /** Number of {@link #embedAll} calls so far. */
    public int calls() {
        return calls;
    }

    /** Total number of texts embedded so far. */
    public int embeddedTexts() {
        return embeddedTexts;
    }

    private static float[] embedText(String text) {
        float[] vector = new float[DIMENSIONS];
        for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (word.isEmpty() || STOP_WORDS.contains(word)) {
                continue;
            }
            int hash = word.hashCode();
            vector[Math.floorMod(hash, DIMENSIONS)] += (hash & 1) == 0 ? 1f : -1f;
        }
        double norm = 0;
        for (float value : vector) {
            norm += value * value;
        }
        if (norm == 0) {
            vector[0] = 1f;
            return vector;
        }
        float scale = (float) (1.0 / Math.sqrt(norm));
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= scale;
        }
        return vector;
    }
}
