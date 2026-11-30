package com.fixforward.ai.structured;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * Converts a completed Spring AI chat response into a caller-selected Java type.
 *
 * Spring AI supplies the schema-format instructions and entity conversion through
 * ChatClient.CallResponseSpec.entity(Class). Provider-native JSON Schema mode is
 * deliberately not enabled because the configured Groq Llama model does not
 * currently advertise native JSON Schema support. R4.9 performs business validation.
 */
@Service
public class StructuredOutputService {

    private final ChatClient chatClient;

    public StructuredOutputService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /**
     * Requests structured output and maps the model response to the supplied Java type.
     * This method performs basic request checks only; it does not validate business rules.
     *
     * @param systemPrompt trusted application instructions for the task
     * @param userPrompt task input, including explicitly delimited untrusted OCR text
     * @param responseType target Java class for Spring AI entity conversion
     * @param <T> target response type
     * @return mapped structured response
     */
    public <T> T generate(String systemPrompt, String userPrompt, Class<T> responseType) {
        if (systemPrompt == null || systemPrompt.isBlank()) {
            throw new IllegalArgumentException("System prompt must not be blank.");
        }
        if (userPrompt == null || userPrompt.isBlank()) {
            throw new IllegalArgumentException("User prompt must not be blank.");
        }
        if (responseType == null) {
            throw new IllegalArgumentException("Structured response type must not be null.");
        }

        T response = chatClient.prompt()
                .system(systemPrompt.strip())
                .user(userPrompt.strip())
                .call()
                .entity(responseType);

        if (response == null) {
            throw new IllegalStateException("AI provider returned an empty structured response.");
        }
        return response;
    }
}
