package com.techorda.neuro.module3.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.techorda.neuro.module3.config.RagProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.util.StringUtils;

/** {@link LlmClient} for Gemini, Azure OpenAI and any OpenAI-compatible chat completions API. */
public class OpenAiCompatibleLlmClient implements LlmClient {

    private final ModelEndpoint endpoint;
    private final RagProperties.Chat settings;
    private final ModelApiCaller caller;

    /**
     * @param settings chat model connection and generation parameters
     * @param caller   HTTP caller that adds retries
     */
    public OpenAiCompatibleLlmClient(RagProperties.Chat settings, ModelApiCaller caller) {
        this.endpoint = new ModelEndpoint(settings);
        this.settings = settings;
        this.caller = caller;
    }

    @Override
    public String modelName() {
        return endpoint.model();
    }

    /**
     * Calls {@code chat/completions} with the configured model, temperature and optional token limit,
     * and returns the text of the first choice.
     */
    @Override
    public String complete(List<ChatMessage> messages) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", settings.model());
        body.put("messages", messages);
        body.put("temperature", settings.temperature());
        if (settings.maxTokens() != null) {
            body.put("max_tokens", settings.maxTokens());
        }

        JsonNode response = caller.post(endpoint, ModelEndpoint.OPERATION_CHAT, body);
        String text = response.path("choices").path(0).path("message").path("content").asText("");
        if (!StringUtils.hasText(text)) {
            throw new ModelApiException("Model '" + endpoint.model() + "' returned an empty reply");
        }
        return text.strip();
    }
}
