package com.techorda.neuro.module4.search;

import com.techorda.neuro.module4.config.RagProperties;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Registry of the available search strategies; the active one is chosen by {@code rag.search.strategy}. */
@Component
public class ChunkSearchStrategies {

    private final Map<String, ChunkSearchStrategy> byName;
    private final String activeName;

    public ChunkSearchStrategies(List<ChunkSearchStrategy> strategies, RagProperties properties) {
        this.byName = strategies.stream().collect(Collectors.toUnmodifiableMap(ChunkSearchStrategy::name, Function.identity()));
        this.activeName = properties.search().strategy();
        get(activeName); // fail fast at startup on a misspelt strategy
    }

    /** The strategy used by the chat endpoint. */
    public ChunkSearchStrategy active() {
        return get(activeName);
    }

    /** @throws IllegalArgumentException if no strategy has this name */
    public ChunkSearchStrategy get(String name) {
        ChunkSearchStrategy strategy = byName.get(name);
        if (strategy == null) {
            throw new UnknownSearchStrategyException("Unknown search strategy '" + name + "'. Available: "
                    + byName.keySet().stream().sorted().toList());
        }
        return strategy;
    }

    /** Names of all strategies, sorted. */
    public List<String> names() {
        return byName.keySet().stream().sorted().toList();
    }
}
