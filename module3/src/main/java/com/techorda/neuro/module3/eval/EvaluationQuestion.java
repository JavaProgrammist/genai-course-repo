package com.techorda.neuro.module3.eval;

/**
 * One line of the evaluation set: a question and the document that holds its answer.
 *
 * @param expectedDocumentId id (front matter) of the document that must be retrieved
 */
public record EvaluationQuestion(String id, String question, String expectedDocumentId) {
}
