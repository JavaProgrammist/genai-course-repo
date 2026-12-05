package com.techorda.neuro.module4.embedding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;

class CachingEmbeddingClientTest {

    private final EmbeddingClient delegate = mock(EmbeddingClient.class);

    private CachingEmbeddingClient client(int maxEntries) {
        when(delegate.embedAll(anyList())).thenAnswer(call -> {
            List<String> texts = call.getArgument(0);
            return texts.stream().map(text -> new float[] {text.length()}).toList();
        });
        when(delegate.embed(org.mockito.ArgumentMatchers.anyString())).thenAnswer(call -> {
            String text = call.getArgument(0);
            return new float[] {text.length()};
        });
        return new CachingEmbeddingClient(delegate, maxEntries);
    }

    @Test
    void embed_sameTextTwice_callsTheModelOnce() {
        CachingEmbeddingClient client = client(10);

        assertThat(client.embed("hello")).containsExactly(5f);
        assertThat(client.embed("hello")).containsExactly(5f);

        verify(delegate, times(1)).embed("hello");
    }

    @Test
    void embed_returnsACopy_soCallersCannotCorruptTheCache() {
        CachingEmbeddingClient client = client(10);

        client.embed("hello")[0] = 99f;

        assertThat(client.embed("hello")).containsExactly(5f);
    }

    @Test
    void embed_evictsTheLeastRecentlyUsedText() {
        CachingEmbeddingClient client = client(2);

        client.embed("a");
        client.embed("bb");
        client.embed("a");   // "bb" is now the least recently used
        client.embed("ccc"); // evicts "bb"
        client.embed("bb");  // must be fetched again

        verify(delegate, times(1)).embed("a");
        verify(delegate, times(2)).embed("bb");
    }

    @Test
    void embedAll_isPassedThroughWithoutCaching() {
        CachingEmbeddingClient client = client(10);

        client.embedAll(List.of("x", "y"));
        client.embedAll(List.of("x", "y"));

        verify(delegate, times(2)).embedAll(List.of("x", "y"));
    }

    @Test
    void modelNameAndDimensions_comeFromTheDelegate() {
        when(delegate.modelName()).thenReturn("m");
        when(delegate.dimensions()).thenReturn(256);
        CachingEmbeddingClient client = new CachingEmbeddingClient(delegate, 1);

        assertThat(client.modelName()).isEqualTo("m");
        assertThat(client.dimensions()).isEqualTo(256);
    }
}
