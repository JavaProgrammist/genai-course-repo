package com.techorda.neuro.module4.search;

import com.techorda.neuro.module4.retrieval.Retriever;
import org.springframework.stereotype.Component;

/** Searches with the question exactly as typed (no LLM involved). */
@Component
public class PlainSearchPipeline implements SearchPipeline {

    private final Retriever retriever;

    public PlainSearchPipeline(Retriever retriever) {
        this.retriever = retriever;
    }

    @Override
    public String name() {
        return "plain";
    }

    @Override
    public SearchOutcome search(String question, String category, int limit) {
        return new SearchOutcome(question, retriever.retrieve(question, category, limit), 0, false);
    }
}
