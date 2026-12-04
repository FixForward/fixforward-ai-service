package com.fixforward.ai.structured;

import com.fixforward.ai.domain.enums.AiUsageStatus;
import com.fixforward.ai.dto.AiUsageContext;
import com.fixforward.ai.service.AiUsageLoggingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * Converts a completed Spring AI chat response into a caller-selected Java type.
 *
 * Provider invocation failures and structured-response conversion failures
 * are deliberately classified separately.
 *
 * Usage metadata is persisted without prompts, document contents, model
 * responses, credentials, or raw exception messages.
 */
@Service
public class StructuredOutputService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(StructuredOutputService.class);

    private static final String PROVIDER_ERROR_CODE = "AI_PROVIDER_ERROR";
    private static final String INVALID_OUTPUT_ERROR_CODE = "INVALID_STRUCTURED_OUTPUT";

    private final ChatClient chatClient;
    private final AiUsageLoggingService usageLoggingService;
    private final String configuredModel;

    @Autowired
    public StructuredOutputService(
            ChatClient chatClient,
            AiUsageLoggingService usageLoggingService,
            @Value("${spring.ai.openai.chat.model:unknown}") String configuredModel) {
        this.chatClient = chatClient;
        this.usageLoggingService = usageLoggingService;
        this.configuredModel = configuredModel;
    }

    /**
     * Compatibility constructor for isolated unit tests and legacy callers.
     * Production orchestration uses the contextual overload below.
     */
    public StructuredOutputService(ChatClient chatClient) {
        this.chatClient = chatClient;
        this.usageLoggingService = null;
        this.configuredModel = "unknown";
    }

    /**
     * Compatibility overload. Calls made without usage context are not logged.
     */
    public <T> T generate(
            String systemPrompt,
            String userPrompt,
            Class<T> responseType) {

        return generate(systemPrompt, userPrompt, responseType, null);
    }

    /**
     * Requests structured output, maps the response, and records safe
     * operational metadata for the application-level model invocation.
     *
     * @param systemPrompt trusted application instructions
     * @param userPrompt task input; never persisted by usage logging
     * @param responseType target response class
     * @param usageContext non-sensitive operation and correlation metadata
     * @param <T> target response type
     * @return mapped structured response
     */
    public <T> T generate(
            String systemPrompt,
            String userPrompt,
            Class<T> responseType,
            AiUsageContext usageContext) {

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

        if (usageContext == null && usageLoggingService != null) {
            throw new IllegalArgumentException(
                    "Usage context is required for production model calls.");
        }

        ChatClient.ChatClientRequestSpec requestSpec = chatClient.prompt()
                .system(systemPrompt.strip())
                .user(userPrompt.strip());

        final ChatClient.CallResponseSpec responseSpec;
        final long startedAtNanos = System.nanoTime();

        try {
            responseSpec = requestSpec.call();
        } catch (RuntimeException exception) {
            recordSafely(
                    usageContext,
                    UsageSnapshot.empty(),
                    elapsedMillis(startedAtNanos),
                    AiUsageStatus.FAILED,
                    PROVIDER_ERROR_CODE);

            throw new AiProviderCallException(
                    "AI provider call failed.",
                    exception);
        }

        final long invocationDurationMs = elapsedMillis(startedAtNanos);
        if (responseSpec == null) {
            recordSafely(
                    usageContext,
                    UsageSnapshot.empty(),
                    invocationDurationMs,
                    AiUsageStatus.FAILED,
                    INVALID_OUTPUT_ERROR_CODE);

            throw new InvalidStructuredOutputException(
                    "AI provider returned no structured response.");
        }

        UsageSnapshot usageSnapshot = readUsage(responseSpec);

        final T response;

        try {
            response = responseSpec.entity(responseType);
        } catch (RuntimeException exception) {
            recordSafely(
                    usageContext,
                    usageSnapshot,
                    invocationDurationMs,
                    AiUsageStatus.FAILED,
                    INVALID_OUTPUT_ERROR_CODE);

            throw new InvalidStructuredOutputException(
                    "AI provider response could not be converted to the requested structured type.",
                    exception);
        }

        if (response == null) {
            recordSafely(
                    usageContext,
                    usageSnapshot,
                    invocationDurationMs,
                    AiUsageStatus.FAILED,
                    INVALID_OUTPUT_ERROR_CODE);

            throw new InvalidStructuredOutputException(
                    "AI provider returned an empty structured response.");
        }

        recordSafely(
                usageContext,
                usageSnapshot,
                invocationDurationMs,
                AiUsageStatus.SUCCESS,
                null);

        return response;
    }

    /**
     * Reads provider-reported metadata only. Missing values remain null.
     * Metadata retrieval failure does not change the model-call outcome.
     */
    private UsageSnapshot readUsage(
            ChatClient.CallResponseSpec responseSpec) {

        try {
            var chatResponse = responseSpec.chatResponse();

            if (chatResponse == null || chatResponse.getMetadata() == null) {
                return UsageSnapshot.empty();
            }

            var metadata = chatResponse.getMetadata();
            var usage = metadata.getUsage();

            if (usage == null) {
                return new UsageSnapshot(
                        metadata.getModel(),
                        null,
                        null,
                        null);
            }

            return new UsageSnapshot(
                    metadata.getModel(),
                    usage.getPromptTokens(),
                    usage.getCompletionTokens(),
                    usage.getTotalTokens());

        } catch (RuntimeException ignored) {
            return UsageSnapshot.empty();
        }
    }

    /**
     * Usage logging is best-effort and must never mask the provider result
     * or the original safe application exception.
     */
    private void recordSafely(
            AiUsageContext context,
            UsageSnapshot usage,
            long durationMs,
            AiUsageStatus status,
            String errorCode) {

        if (context == null || usageLoggingService == null) {
            return;
        }

        try {
            usageLoggingService.record(
                    context,
                    sanitizeModel(usage.model()),
                    usage.promptTokens(),
                    usage.completionTokens(),
                    usage.totalTokens(),
                    durationMs,
                    status,
                    errorCode);
        } catch (RuntimeException ignored) {
            LOGGER.warn(
                    "AI usage metadata persistence failed for operation {} and correlation {}",
                    context.operation(),
                    context.correlationId());
        }
    }

    /**
     * Model identifiers are operational metadata. Restrict their stored
     * characters and length so arbitrary response metadata cannot introduce
     * sensitive or unbounded values into the usage table.
     */
    private String sanitizeModel(String responseModel) {
        String candidate = responseModel;

        if (candidate == null || candidate.isBlank()) {
            candidate = configuredModel;
        }

        if (candidate == null || candidate.isBlank()) {
            candidate = "unknown";
        }

        String sanitized = candidate.trim()
                .replaceAll("[^A-Za-z0-9._:/-]", "_");

        if (sanitized.isBlank()) {
            sanitized = "unknown";
        }

        return sanitized.length() > 150
                ? sanitized.substring(0, 150)
                : sanitized;
    }

    private long elapsedMillis(long startedAtNanos) {
        return Math.max(
                0L,
                TimeUnit.NANOSECONDS.toMillis(
                        System.nanoTime() - startedAtNanos));
    }

    private record UsageSnapshot(
            String model,
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens) {

        private static UsageSnapshot empty() {
            return new UsageSnapshot(null, null, null, null);
        }
    }
}