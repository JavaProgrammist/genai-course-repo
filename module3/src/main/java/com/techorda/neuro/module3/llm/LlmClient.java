package com.techorda.neuro.module3.llm;

import java.util.List;

/** Base Gen AI capability: send a conversation, get the model's reply. */
public interface LlmClient {

    /** Name of the underlying model (for logs and API responses). */
    String modelName();

    /**
     * Sends the whole conversation to the model and waits for the answer.
     *
     * @param messages the conversation in order (usually a system message followed by a user message)
     * @return the assistant reply text, never blank
     * @throws ModelApiException if the call fails or the reply is empty
     */
    String complete(List<ChatMessage> messages);
}
