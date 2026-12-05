package com.techorda.neuro.module4.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.techorda.neuro.module4.llm.LlmClient;
import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import com.techorda.neuro.module4.retrieval.Retriever;
import com.techorda.neuro.module4.store.ChunkHit;
import com.techorda.neuro.module4.support.TestSettings;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The three concrete strategies, with a fake retriever and a scripted LLM. */
class SearchPipelineStrategiesTest {

    private final Retriever retriever = mock(Retriever.class);
    private final LlmClient llm = mock(LlmClient.class);

    private static RetrievedChunk chunk(String id) {
        return new RetrievedChunk(new ChunkHit(id, "doc", "Doc", "c", "1", "Doc > " + id, "text " + id, 0.5), 1, 1, 0.03);
    }

    @Test
    void plain_searchesWithTheQuestionAsTypedAndUsesNoLlm() {
        when(retriever.retrieve("question", null, 3)).thenReturn(List.of(chunk("a")));

        SearchOutcome outcome = new PlainSearchPipeline(retriever).search("question", null, 3);

        assertThat(outcome.searchQuery()).isEqualTo("question");
        assertThat(outcome.chunks()).hasSize(1);
        assertThat(outcome.llmCalls()).isZero();
    }

    @Test
    void rewrite_searchesWithTheRewrittenQuery() {
        when(llm.complete(any())).thenReturn("sev1 acknowledge time");
        when(retriever.retrieve("sev1 acknowledge time", "process", 3)).thenReturn(List.of(chunk("a")));

        SearchOutcome outcome = new RewriteSearchPipeline(retriever, new QueryRewriter(llm)).search("вопрос", "process", 3);

        assertThat(outcome.searchQuery()).isEqualTo("sev1 acknowledge time");
        assertThat(outcome.llmCalls()).isEqualTo(1);
    }

    @Test
    void rerank_fetchesWideCandidateListThenKeepsOnlyTheSelectedChunks() {
        // settings: rerank-candidates = 6 (TestSettings), limit = 2
        List<RetrievedChunk> candidates = List.of(chunk("a"), chunk("b"), chunk("c"), chunk("d"), chunk("e"), chunk("f"));
        when(retriever.retrieve("rewritten", null, 6)).thenReturn(candidates);
        when(llm.complete(any())).thenReturn("rewritten", "[3]"); // rewrite, then re-rank
        RerankSearchPipeline pipeline = new RerankSearchPipeline(
                retriever, new QueryRewriter(llm), new LlmReranker(llm), TestSettings.properties(true, "x"));

        SearchOutcome outcome = pipeline.search("question", null, 2);

        assertThat(outcome.searchQuery()).isEqualTo("rewritten");
        assertThat(outcome.chunks()).extracting(c -> c.chunk().chunkId()).containsExactly("c");
        assertThat(outcome.llmCalls()).isEqualTo(2);
        verify(retriever).retrieve("rewritten", null, 6);
    }

    @Test
    void plainRerank_searchesWithTheQuestionAsTypedAndMakesOneLlmCall() {
        List<RetrievedChunk> candidates = List.of(chunk("a"), chunk("b"), chunk("c"));
        when(retriever.retrieve("question", null, 6)).thenReturn(candidates);
        when(llm.complete(any())).thenReturn("[2, 1]");
        PlainRerankSearchPipeline pipeline = new PlainRerankSearchPipeline(
                retriever, new LlmReranker(llm), TestSettings.properties(true, "x"));

        SearchOutcome outcome = pipeline.search("question", null, 5);

        assertThat(outcome.searchQuery()).isEqualTo("question");
        assertThat(outcome.chunks()).extracting(c -> c.chunk().chunkId()).containsExactly("b", "a");
        assertThat(outcome.llmCalls()).isEqualTo(1);
        assertThat(outcome.degraded()).isFalse();
    }

    @Test
    void rerank_modelFailure_marksTheOutcomeDegradedButKeepsFirstStageChunks() {
        when(retriever.retrieve("q", null, 6)).thenReturn(List.of(chunk("a"), chunk("b")));
        when(llm.complete(any())).thenReturn("q", "no list here");
        RerankSearchPipeline pipeline = new RerankSearchPipeline(
                retriever, new QueryRewriter(llm), new LlmReranker(llm), TestSettings.properties(true, "x"));

        SearchOutcome outcome = pipeline.search("question", null, 5);

        assertThat(outcome.degraded()).isTrue();
        assertThat(outcome.chunks()).extracting(c -> c.chunk().chunkId()).containsExactly("a", "b");
    }

    @Test
    void rerank_limitLargerThanCandidateSetting_fetchesAtLeastLimit() {
        when(retriever.retrieve(any(), any(), anyInt())).thenReturn(List.of());
        when(llm.complete(any())).thenReturn("q");
        RerankSearchPipeline pipeline = new RerankSearchPipeline(
                retriever, new QueryRewriter(llm), new LlmReranker(llm), TestSettings.properties(true, "x"));

        pipeline.search("question", null, 9);

        verify(retriever).retrieve("q", null, 9);
    }
}
