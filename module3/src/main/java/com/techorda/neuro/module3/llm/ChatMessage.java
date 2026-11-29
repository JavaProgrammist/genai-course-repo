package com.techorda.neuro.module3.llm;

/** One message of a chat conversation. */
public record ChatMessage(String role, String content) {

    /** Creates a {@code system} message: the instructions that define how the model must behave. */
    public static ChatMessage system(String content) {
        return new ChatMessage("system", content);
    }

    /** Creates a {@code user} message: the question or request that the model answers. */
    public static ChatMessage user(String content) {
        return new ChatMessage("user", content);
    }
}
