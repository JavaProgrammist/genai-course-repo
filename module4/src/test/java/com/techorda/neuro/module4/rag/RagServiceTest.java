package com.techorda.neuro.module4.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.techorda.neuro.module4.config.RagProperties;
import com.techorda.neuro.module4.embedding.EmbeddingClient;
import com.techorda.neuro.module4.llm.ChatMessage;
import com.techorda.neuro.module4.llm.LlmClient;
import com.techorda.neuro.module4.llm.ModelApiException;
import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import com.techorda.neuro.module4.retrieval.ChunkRetriever;
import com.techorda.neuro.module4.search.PlainChunkSearch;
import com.techorda.neuro.module4.search.QueryRewriter;
import com.techorda.neuro.module4.search.RewriteChunkSearch;
import com.techorda.neuro.module4.search.ChunkSearchStrategies;
import com.techorda.neuro.module4.store.ChunkHit;
import com.techorda.neuro.module4.support.TestSettings;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RagServiceTest {

    private static final String QUESTION = "Hallo! How fast is a SEV1 ack?";

    private final ChunkRetriever retriever = mock(ChunkRetriever.class);
    private final LlmClient llm = mock(LlmClient.class);
    private final EmbeddingClient embeddings = mock(EmbeddingClient.class);
    private final PromptBuilder prompts = new PromptBuilder();

    @BeforeEach
    void setUp() {
        when(llm.modelName()).thenReturn("chat-model");
        when(embeddings.modelName()).thenReturn("embed-model");
    }

    private RagService service(boolean rewrite) {
        RagProperties properties = TestSettings.properties(rewrite, "data/handbook");
        ChunkSearchStrategies strategies = new ChunkSearchStrategies(List.of(
                new PlainChunkSearch(retriever),
                new RewriteChunkSearch(retriever, new QueryRewriter(llm))), properties);
        return new RagService(strategies, llm, embeddings, prompts, properties);
    }

    private static RetrievedChunk chunk() {
        ChunkHit hit = new ChunkHit("incident-response#1", "incident-response", "Incident Response Process",
                "process", "3.0", "Incident Response Process > Severity levels", "SEV1: 5 minutes.", 0.8);
        return new RetrievedChunk(hit, 1, 3, 0.03);
    }

    @Test
    void ask_withRewrite_searchesWithRewrittenQueryAndAnswersFromDocuments() {
        when(llm.complete(any())).thenReturn("SEV1 acknowledge time", "Within 5 minutes [1].");
        when(retriever.retrieveChunks("SEV1 acknowledge time", null, TestSettings.TOP_K)).thenReturn(List.of(chunk()));

        RagAnswer answer = service(true).ask(QUESTION, null, false);

        assertThat(answer.searchQuery()).isEqualTo("SEV1 acknowledge time");
        assertThat(answer.answer()).isEqualTo("Within 5 minutes [1].");
        assertThat(answer.baselineAnswer()).isNull();
        assertThat(answer.chatModel()).isEqualTo("chat-model");
        assertThat(answer.embeddingModel()).isEqualTo("embed-model");
        assertThat(answer.sources()).singleElement().satisfies(source -> {
            assertThat(source.index()).isEqualTo(1);
            assertThat(source.documentId()).isEqualTo("incident-response");
            assertThat(source.vectorRank()).isEqualTo(1);
            assertThat(source.textRank()).isEqualTo(3);
        });

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMessage>> prompt = ArgumentCaptor.forClass(List.class);
        verify(llm, org.mockito.Mockito.times(2)).complete(prompt.capture());
        List<ChatMessage> generation = prompt.getAllValues().get(1);
        // The ORIGINAL question and the found documents travel together in one prompt.
        assertThat(generation.get(1).content()).contains("SEV1: 5 minutes.").endsWith("Question: " + QUESTION);
    }

    @Test
    void ask_rewriteDisabled_usesQuestionAsIsAndCallsLlmOnce() {
        when(llm.complete(any())).thenReturn("Answer [1].");
        when(retriever.retrieveChunks(QUESTION, "process", TestSettings.TOP_K)).thenReturn(List.of(chunk()));

        RagAnswer answer = service(false).ask(QUESTION, "process", false);

        assertThat(answer.searchQuery()).isEqualTo(QUESTION);
        verify(llm, org.mockito.Mockito.times(1)).complete(any());
    }

    @Test
    void ask_rewriteFails_fallsBackToOriginalQuestion() {
        when(llm.complete(any()))
                .thenThrow(new ModelApiException("boom"))
                .thenReturn("Answer [1].");
        when(retriever.retrieveChunks(eq(QUESTION), any(), eq(TestSettings.TOP_K))).thenReturn(List.of(chunk()));

        RagAnswer answer = service(true).ask(QUESTION, null, false);

        assertThat(answer.searchQuery()).isEqualTo(QUESTION);
        assertThat(answer.answer()).isEqualTo("Answer [1].");
    }

    @Test
    void ask_blankRewrite_fallsBackToOriginalQuestion() {
        // complete() never returns blank in production, but a cleaned reply (e.g. only quotes) can be empty.
        when(llm.complete(any())).thenReturn("\"\"", "Answer [1].");
        when(retriever.retrieveChunks(eq(QUESTION), any(), eq(TestSettings.TOP_K))).thenReturn(List.of(chunk()));

        assertThat(service(true).ask(QUESTION, null, false).searchQuery()).isEqualTo(QUESTION);
    }

    @Test
    void ask_nothingFound_repliesNotFoundWithoutCallingTheModelForAnswer() {
        when(retriever.retrieveChunks(any(), any(), eq(TestSettings.TOP_K))).thenReturn(List.of());

        RagAnswer answer = service(false).ask(QUESTION, null, false);

        assertThat(answer.answer()).isEqualTo(PromptBuilder.NOT_FOUND_REPLY);
        assertThat(answer.sources()).isEmpty();
        verify(llm, never()).complete(any());
    }

    @Test
    void ask_compare_addsPlainModelAnswerWithoutDocuments() {
        when(llm.complete(any())).thenReturn("Answer [1].", "I do not know.");
        when(retriever.retrieveChunks(any(), any(), eq(TestSettings.TOP_K))).thenReturn(List.of(chunk()));

        RagAnswer answer = service(false).ask(QUESTION, null, true);

        assertThat(answer.answer()).isEqualTo("Answer [1].");
        assertThat(answer.baselineAnswer()).isEqualTo("I do not know.");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMessage>> prompt = ArgumentCaptor.forClass(List.class);
        verify(llm, org.mockito.Mockito.times(2)).complete(prompt.capture());
        assertThat(prompt.getAllValues().get(1).get(1).content()).isEqualTo(QUESTION);
    }

    @Test
    void ask_generationFails_propagates() {
        when(llm.complete(any())).thenThrow(new ModelApiException("down"));
        when(retriever.retrieveChunks(any(), any(), eq(TestSettings.TOP_K))).thenReturn(List.of(chunk()));

        assertThatThrownBy(() -> service(false).ask(QUESTION, null, false))
                .isInstanceOf(ModelApiException.class);
    }
}
