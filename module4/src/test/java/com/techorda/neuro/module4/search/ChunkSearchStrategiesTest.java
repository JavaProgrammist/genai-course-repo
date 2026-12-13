package com.techorda.neuro.module4.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.techorda.neuro.module4.support.TestSettings;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChunkSearchStrategiesTest {

    private static ChunkSearchStrategy named(String name) {
        return new ChunkSearchStrategy() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public ChunkSearchResult search(String question, String category, int limit) {
                return new ChunkSearchResult(question, List.of(), 0, false);
            }
        };
    }

    @Test
    void active_isTheConfiguredStrategy() {
        ChunkSearchStrategies strategies = new ChunkSearchStrategies(List.of(named("plain"), named("rewrite")),
                TestSettings.properties(true, "x")); // "rewrite"

        assertThat(strategies.active().name()).isEqualTo("rewrite");
        assertThat(strategies.names()).containsExactly("plain", "rewrite");
    }

    @Test
    void get_unknownName_mentionsTheNameAndAvailableStrategies() {
        ChunkSearchStrategies strategies = new ChunkSearchStrategies(List.of(named("plain"), named("rewrite")),
                TestSettings.properties(false, "x"));

        assertThatThrownBy(() -> strategies.get("magic"))
                .isInstanceOf(UnknownSearchStrategyException.class)
                .hasMessageContaining("magic").hasMessageContaining("plain").hasMessageContaining("rewrite");
    }

    @Test
    void constructor_misspeltConfiguredStrategy_failsFast() {
        assertThatThrownBy(() -> new ChunkSearchStrategies(List.of(named("plain")), TestSettings.properties(true, "x")))
                .isInstanceOf(UnknownSearchStrategyException.class);
    }
}
