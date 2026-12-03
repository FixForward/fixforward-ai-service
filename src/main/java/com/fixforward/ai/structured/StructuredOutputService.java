package com.fixforward.ai.structured;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * Converts a completed Spring AI chat response into a caller-selected Java type.
 *
 * Provider invocation failures and structured-response conversion failures
 * are deliberately classified separately.
 */
@Service
public class StructuredOutputService {

    private final ChatClient chatClient;

    public StructuredOutputService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /**
     * Requests structured output and maps the model response to the supplied Java type.
     *
     * @param systemPrompt trusted application instructions for the task
     * @param userPrompt task input, including explicitly delimited untrusted OCR text
     * @param responseType target response class
     * @param <T> target response type
     * @return mapped structured response
     */
    public <T> T generate(
            String systemPrompt,
            String userPrompt,
            Class<T> responseType) {

        // These checks are local request validation, not provider failures.
        if (systemPrompt == null || systemPrompt.isBlank()) {
            throw new IllegalArgumentException(
                    "System prompt must not be blank.");
        }

        if (userPrompt == null || userPrompt.isBlank()) {
            throw new IllegalArgumentException(
                    "User prompt must not be blank.");
        }

        if (responseType == null) {
            throw new IllegalArgumentException(
                    "Structured response type must not be null.");
        }

        ChatClient.ChatClientRequestSpec requestSpec = chatClient.prompt()
                .system(systemPrompt.strip())
                .user(userPrompt.strip());

        final ChatClient.CallResponseSpec responseSpec;

        try {
            // The call operation is the upstream provider invocation boundary.
            responseSpec = requestSpec.call();
        } catch (RuntimeException exception) {
            throw new AiProviderCallException(
                    "AI provider call failed.",
                    exception);
        }

        if (responseSpec == null) {
            throw new InvalidStructuredOutputException(
                    "AI provider returned no structured response.");
        }

        final T response;

        try {
            // Conversion errors are structured-output failures, not provider
            // transport failures.
            response = responseSpec.entity(responseType);
        } catch (RuntimeException exception) {
            throw new InvalidStructuredOutputException(
                    "AI provider response could not be converted to the requested structured type.",
                    exception);
        }

        if (response == null) {
            throw new InvalidStructuredOutputException(
                    "AI provider returned an empty structured response.");
        }

        return response;
    }
}