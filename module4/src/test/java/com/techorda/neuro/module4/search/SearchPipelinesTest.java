package com.techorda.neuro.module4.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.techorda.neuro.module4.support.TestSettings;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchPipelinesTest {

    private static SearchPipeline named(String name) {
        return new SearchPipeline() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public SearchOutcome search(String question, String category, int limit) {
                return new SearchOutcome(question, List.of(), 0, false);
            }
        };
    }

    @Test
    void active_isTheConfiguredStrategy() {
        SearchPipelines pipelines = new SearchPipelines(List.of(named("plain"), named("rewrite")),
                TestSettings.properties(true, "x")); // "rewrite"

        assertThat(pipelines.active().name()).isEqualTo("rewrite");
        assertThat(pipelines.names()).containsExactly("plain", "rewrite");
    }

    @Test
    void get_unknownName_mentionsTheNameAndAvailableStrategies() {
        SearchPipelines pipelines = new SearchPipelines(List.of(named("plain"), named("rewrite")),
                TestSettings.properties(false, "x"));

        assertThatThrownBy(() -> pipelines.get("magic"))
                .isInstanceOf(UnknownSearchStrategyException.class)
                .hasMessageContaining("magic").hasMessageContaining("plain").hasMessageContaining("rewrite");
    }

    @Test
    void constructor_misspeltConfiguredStrategy_failsFast() {
        assertThatThrownBy(() -> new SearchPipelines(List.of(named("plain")), TestSettings.properties(true, "x")))
                .isInstanceOf(UnknownSearchStrategyException.class);
    }
}
