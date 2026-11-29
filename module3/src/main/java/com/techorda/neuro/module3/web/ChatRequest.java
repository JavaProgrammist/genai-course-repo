package com.techorda.neuro.module3.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/chat}.
 *
 * @param category optional document category filter
 * @param compare  also return the plain model's answer (without the handbook) for comparison
 */
public record ChatRequest(
        @NotBlank @Size(max = ChatRequest.MAX_QUESTION_CHARS) String question,
        @Size(max = 64) String category,
        boolean compare) {

    public static final int MAX_QUESTION_CHARS = 1000;
}
