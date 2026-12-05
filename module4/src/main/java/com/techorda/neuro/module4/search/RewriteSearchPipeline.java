package com.techorda.neuro.module4.search;

import com.techorda.neuro.module4.retrieval.Retriever;
import org.springframework.stereotype.Component;

/** The Module 3 production behaviour: the LLM rewrites the question into one English query, then hybrid search. */
@Component
public class RewriteSearchPipeline implements SearchPipeline {

    private final Retriever retriever;
    private final QueryRewriter rewriter;

    public RewriteSearchPipeline(Retriever retriever, QueryRewriter rewriter) {
        this.retriever = retriever;
        this.rewriter = rewriter;
    }

    @Override
    public String name() {
        return "rewrite";
    }

    @Override
    public SearchOutcome search(String question, String category, int limit) {
        QueryRewriter.Rewrite rewrite = rewriter.rewrite(question);
        return new SearchOutcome(rewrite.query(), retriever.retrieve(rewrite.query(), category, limit), 1,
                rewrite.degraded());
    }
}
