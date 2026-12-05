package com.techorda.neuro.module4.search;

import com.techorda.neuro.module4.config.RagProperties;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Registry of the available search strategies; the active one is chosen by {@code rag.search.strategy}. */
@Component
public class SearchPipelines {

    private final Map<String, SearchPipeline> byName;
    private final String activeName;

    public SearchPipelines(List<SearchPipeline> pipelines, RagProperties properties) {
        this.byName = pipelines.stream().collect(Collectors.toUnmodifiableMap(SearchPipeline::name, Function.identity()));
        this.activeName = properties.search().strategy();
        get(activeName); // fail fast at startup on a misspelt strategy
    }

    /** The strategy used by the chat endpoint. */
    public SearchPipeline active() {
        return get(activeName);
    }

    /** @throws IllegalArgumentException if no strategy has this name */
    public SearchPipeline get(String name) {
        SearchPipeline pipeline = byName.get(name);
        if (pipeline == null) {
            throw new UnknownSearchStrategyException("Unknown search strategy '" + name + "'. Available: "
                    + byName.keySet().stream().sorted().toList());
        }
        return pipeline;
    }

    /** Names of all strategies, sorted. */
    public List<String> names() {
        return byName.keySet().stream().sorted().toList();
    }
}
