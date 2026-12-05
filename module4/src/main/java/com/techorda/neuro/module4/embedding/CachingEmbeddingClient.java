package com.techorda.neuro.module4.embedding;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Remembers the embeddings of recent query texts. The same text always gives the same vector, so repeated
 * questions (and repeated benchmark runs) cost no API request and cannot hit the provider's rate limit.
 * Batch embedding for indexing is passed through: chunks are already de-duplicated by content hash.
 */
public class CachingEmbeddingClient implements EmbeddingClient {

    /** Enough for the questions of a busy hour; each entry is only a few kilobytes. */
    public static final int DEFAULT_MAX_ENTRIES = 1_000;

    private final EmbeddingClient delegate;
    private final Map<String, float[]> cache;

    public CachingEmbeddingClient(EmbeddingClient delegate, int maxEntries) {
        this.delegate = delegate;
        // Access order + removeEldestEntry = least recently used eviction; guarded by synchronized(cache).
        this.cache = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, float[]> eldest) {
                return size() > maxEntries;
            }
        };
    }

    @Override
    public String modelName() {
        return delegate.modelName();
    }

    @Override
    public int dimensions() {
        return delegate.dimensions();
    }

    @Override
    public List<float[]> embedAll(List<String> texts) {
        return delegate.embedAll(texts);
    }

    @Override
    public float[] embed(String text) {
        synchronized (cache) {
            float[] cached = cache.get(text);
            if (cached != null) {
                return cached.clone();
            }
        }
        // The API call is made outside the lock; two threads asking the same new text at once both pay for it once.
        float[] vector = delegate.embed(text);
        synchronized (cache) {
            cache.put(text, vector.clone());
        }
        return vector;
    }
}
