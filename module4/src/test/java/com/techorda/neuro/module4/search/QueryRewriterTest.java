package com.techorda.neuro.module4.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.techorda.neuro.module4.llm.LlmClient;
import com.techorda.neuro.module4.llm.ModelApiException;
import org.junit.jupiter.api.Test;

class QueryRewriterTest {

    private final LlmClient llm = mock(LlmClient.class);
    private final QueryRewriter rewriter = new QueryRewriter(llm);

    @Test
    void clean_takesFirstLineAndStripsQuotes() {
        assertThat(QueryRewriter.clean("\n  \"SEV1 acknowledge time\"  \nExplanation: ...")).isEqualTo("SEV1 acknowledge time");
    }

    @Test
    void clean_limitsLength() {
        String longReply = "w".repeat(QueryRewriter.MAX_QUERY_CHARS + 50);

        assertThat(QueryRewriter.clean(longReply)).hasSize(QueryRewriter.MAX_QUERY_CHARS);
    }

    @Test
    void clean_blankReply_isEmpty() {
        assertThat(QueryRewriter.clean("  \n \n")).isEmpty();
    }

    @Test
    void rewrite_returnsCleanedModelReply() {
        when(llm.complete(any())).thenReturn("\"SEV1 acknowledge time\"");

        assertThat(rewriter.rewrite("Сколько минут на SEV1?"))
                .isEqualTo(new QueryRewriter.Rewrite("SEV1 acknowledge time", false));
    }

    @Test
    void rewrite_modelFails_returnsOriginalQuestion() {
        when(llm.complete(any())).thenThrow(new ModelApiException("boom"));

        assertThat(rewriter.rewrite("question")).isEqualTo(new QueryRewriter.Rewrite("question", true));
    }

    @Test
    void rewrite_unusableReply_isMarkedDegraded() {
        when(llm.complete(any())).thenReturn("\"\"");

        assertThat(rewriter.rewrite("question")).isEqualTo(new QueryRewriter.Rewrite("question", true));
    }
}
