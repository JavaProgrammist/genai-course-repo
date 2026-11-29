package com.techorda.neuro.module3.llm;

/** Flavour of the HTTP API used to reach a model. */
public enum ApiProvider {
    /** Azure OpenAI style (also used by some gateways): {@code {base}/openai/deployments/{model}/{operation}?api-version=..}, header {@code api-key}. */
    AZURE,
    /** OpenAI-compatible (OpenAI, GitHub Models, Groq, Ollama...): {@code {base}/{operation}}, header {@code Authorization: Bearer}. */
    OPENAI
}
