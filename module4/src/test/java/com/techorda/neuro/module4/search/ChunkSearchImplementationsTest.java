package com.techorda.neuro.module4.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.techorda.neuro.module4.llm.LlmClient;
import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import com.techorda.neuro.module4.retrieval.ChunkRetriever;
import com.techorda.neuro.module4.store.ChunkHit;
import com.techorda.neuro.module4.support.TestSettings;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The three concrete strategies, with a fake retriever and a scripted LLM. */
class ChunkSearchImplementationsTest {

    private final ChunkRetriever retriever = mock(ChunkRetriever.class);
    private final LlmClient llm = mock(LlmClient.class);

    private static RetrievedChunk chunk(String id) {
        return new RetrievedChunk(new ChunkHit(id, "doc", "Doc", "c", "1", "Doc > " + id, "text " + id, 0.5), 1, 1, 0.03);
    }

    @Test
    void plain_searchesWithTheQuestionAsTypedAndUsesNoLlm() {
        when(retriever.retrieveChunks("question", null, 3)).thenReturn(List.of(chunk("a")));

        ChunkSearchResult result = new PlainChunkSearch(retriever).search("question", null, 3);

        assertThat(result.searchQuery()).isEqualTo("question");
        assertThat(result.chunks()).hasSize(1);
        assertThat(result.llmCalls()).isZero();
    }

    @Test
    void rewrite_searchesWithTheRewrittenQuery() {
        when(llm.complete(any())).thenReturn("sev1 acknowledge time");
        when(retriever.retrieveChunks("sev1 acknowledge time", "process", 3)).thenReturn(List.of(chunk("a")));

        ChunkSearchResult result = new RewriteChunkSearch(retriever, new QueryRewriter(llm)).search("вопрос", "process", 3);

        assertThat(result.searchQuery()).isEqualTo("sev1 acknowledge time");
        assertThat(result.llmCalls()).isEqualTo(1);
    }

    @Test
    void rerank_fetchesWideCandidateListThenKeepsOnlyTheSelectedChunks() {
        // settings: rerank-candidates = 6 (TestSettings), limit = 2
        List<RetrievedChunk> candidates = List.of(chunk("a"), chunk("b"), chunk("c"), chunk("d"), chunk("e"), chunk("f"));
        when(retriever.retrieveChunks("rewritten", null, 6)).thenReturn(candidates);
        when(llm.complete(any())).thenReturn("rewritten", "[3]"); // rewrite, then re-rank
        RerankChunkSearch strategy = new RerankChunkSearch(
                retriever, new QueryRewriter(llm), new LlmReranker(llm), TestSettings.properties(true, "x"));

        ChunkSearchResult result = strategy.search("question", null, 2);

        assertThat(result.searchQuery()).isEqualTo("rewritten");
        assertThat(result.chunks()).extracting(c -> c.chunk().chunkId()).containsExactly("c");
        assertThat(result.llmCalls()).isEqualTo(2);
        verify(retriever).retrieveChunks("rewritten", null, 6);
    }

    @Test
    void plainRerank_searchesWithTheQuestionAsTypedAndMakesOneLlmCall() {
        List<RetrievedChunk> candidates = List.of(chunk("a"), chunk("b"), chunk("c"));
        when(retriever.retrieveChunks("question", null, 6)).thenReturn(candidates);
        when(llm.complete(any())).thenReturn("[2, 1]");
        PlainRerankChunkSearch strategy = new PlainRerankChunkSearch(
                retriever, new LlmReranker(llm), TestSettings.properties(true, "x"));

        ChunkSearchResult result = strategy.search("question", null, 5);

        assertThat(result.searchQuery()).isEqualTo("question");
        assertThat(result.chunks()).extracting(c -> c.chunk().chunkId()).containsExactly("b", "a");
        assertThat(result.llmCalls()).isEqualTo(1);
        assertThat(result.degraded()).isFalse();
    }

    @Test
    void rerank_modelFailure_marksTheOutcomeDegradedButKeepsFirstStageChunks() {
        when(retriever.retrieveChunks("q", null, 6)).thenReturn(List.of(chunk("a"), chunk("b")));
        when(llm.complete(any())).thenReturn("q", "no list here");
        RerankChunkSearch strategy = new RerankChunkSearch(
                retriever, new QueryRewriter(llm), new LlmReranker(llm), TestSettings.properties(true, "x"));

        ChunkSearchResult result = strategy.search("question", null, 5);

        assertThat(result.degraded()).isTrue();
        assertThat(result.chunks()).extracting(c -> c.chunk().chunkId()).containsExactly("a", "b");
    }

    @Test
    void rerank_limitLargerThanCandidateSetting_fetchesAtLeastLimit() {
        when(retriever.retrieveChunks(any(), any(), anyInt())).thenReturn(List.of());
        when(llm.complete(any())).thenReturn("q");
        RerankChunkSearch strategy = new RerankChunkSearch(
                retriever, new QueryRewriter(llm), new LlmReranker(llm), TestSettings.properties(true, "x"));

        strategy.search("question", null, 9);

        verify(retriever).retrieveChunks("q", null, 9);
    }
}
