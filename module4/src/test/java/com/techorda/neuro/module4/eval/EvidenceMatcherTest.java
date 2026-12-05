package com.techorda.neuro.module4.eval;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EvidenceMatcherTest {

    @Test
    void contains_ignoresCaseMarkdownEmphasisAndLineBreaks() {
        String chunk = "Tier-1 services have an SLO of **99.9%**. This leaves about\n  43 minutes of `downtime` per month.";

        assertThat(EvidenceMatcher.contains(chunk, "43 Minutes of downtime per month")).isTrue();
        assertThat(EvidenceMatcher.contains(chunk, "SLO of 99.9%")).isTrue();
    }

    @Test
    void contains_absentText_isFalse() {
        assertThat(EvidenceMatcher.contains("Deploy on Monday to Thursday.", "Friday")).isFalse();
    }
}
