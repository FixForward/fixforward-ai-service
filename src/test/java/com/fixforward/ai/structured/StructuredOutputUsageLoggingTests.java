package com.fixforward.ai.structured;

import com.fixforward.ai.domain.enums.AiUsageOperation;
import com.fixforward.ai.domain.enums.AiUsageStatus;
import com.fixforward.ai.dto.AiUsageContext;
import com.fixforward.ai.service.AiUsageLoggingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StructuredOutputUsageLoggingTests {

    private static final UUID CORRELATION_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static final UUID TASK_ID =
            UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    private static final AiUsageContext CONTEXT = new AiUsageContext(
            AiUsageOperation.REPAIR_ASSESSMENT,
            CORRELATION_ID,
            TASK_ID,
            2);

    private ChatClient chatClient;
    private ChatClient.ChatClientRequestSpec requestSpec;
    private ChatClient.CallResponseSpec responseSpec;
    private AiUsageLoggingService usageLoggingService;
    private StructuredOutputService service;

    @BeforeEach
    void setUp() {
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        responseSpec = mock(ChatClient.CallResponseSpec.class);
        usageLoggingService = mock(AiUsageLoggingService.class);

        service = new StructuredOutputService(
                chatClient,
                usageLoggingService,
                "configured-model");

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system("system prompt")).thenReturn(requestSpec);
        when(requestSpec.user("user prompt")).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
    }

    @Test
    void recordsProviderReportedTokenUsageForSuccessfulInvocation() {
        stubProviderUsage("groq-model-v1", 17, 8, 25);

        SampleResponse expected = new SampleResponse("valid");
        when(responseSpec.entity(SampleResponse.class)).thenReturn(expected);

        SampleResponse actual = service.generate(
                "system prompt",
                "user prompt",
                SampleResponse.class,
                CONTEXT);

        assertSame(expected, actual);

        verify(usageLoggingService).record(
                eq(CONTEXT),
                eq("groq-model-v1"),
                eq(17),
                eq(8),
                eq(25),
                longThat(duration -> duration >= 0),
                eq(AiUsageStatus.SUCCESS),
                isNull());
    }

    @Test
    void recordsProviderFailureWithoutRawExceptionDetails() {
        when(requestSpec.call()).thenThrow(
                new IllegalStateException("SECRET_PROVIDER_RESPONSE"));

        AiProviderCallException exception = assertThrows(
                AiProviderCallException.class,
                () -> service.generate(
                        "system prompt",
                        "user prompt",
                        SampleResponse.class,
                        CONTEXT));

        assertEquals("AI provider call failed.", exception.getMessage());
        assertFalse(exception.getMessage().contains("SECRET_PROVIDER_RESPONSE"));

        verify(usageLoggingService).record(
                eq(CONTEXT),
                eq("configured-model"),
                isNull(),
                isNull(),
                isNull(),
                longThat(duration -> duration >= 0),
                eq(AiUsageStatus.FAILED),
                eq("AI_PROVIDER_ERROR"));
    }

    @Test
    void recordsStructuredConversionFailureWithAvailableTokenUsage() {
        stubProviderUsage("groq-model-v1", 20, 5, 25);

        when(responseSpec.entity(SampleResponse.class)).thenThrow(
                new IllegalArgumentException("SECRET_CONVERSION_DETAIL"));

        InvalidStructuredOutputException exception = assertThrows(
                InvalidStructuredOutputException.class,
                () -> service.generate(
                        "system prompt",
                        "user prompt",
                        SampleResponse.class,
                        CONTEXT));

        assertTrue(exception.getMessage().contains("could not be converted"));
        assertFalse(exception.getMessage().contains("SECRET_CONVERSION_DETAIL"));

        verify(usageLoggingService).record(
                eq(CONTEXT),
                eq("groq-model-v1"),
                eq(20),
                eq(5),
                eq(25),
                longThat(duration -> duration >= 0),
                eq(AiUsageStatus.FAILED),
                eq("INVALID_STRUCTURED_OUTPUT"));
    }

    @Test
    void retainsNullTokenCountsWhenProviderMetadataIsUnavailable() {
        SampleResponse expected = new SampleResponse("valid");
        when(responseSpec.entity(SampleResponse.class)).thenReturn(expected);

        // The mocked response spec has no ChatResponse metadata.
        SampleResponse actual = service.generate(
                "system prompt",
                "user prompt",
                SampleResponse.class,
                CONTEXT);

        assertSame(expected, actual);

        verify(usageLoggingService).record(
                eq(CONTEXT),
                eq("configured-model"),
                isNull(),
                isNull(),
                isNull(),
                longThat(duration -> duration >= 0),
                eq(AiUsageStatus.SUCCESS),
                isNull());
    }

    @Test
    void recordsEmptyStructuredResponseAsFailure() {
        stubProviderUsage("groq-model-v1", 10, 4, 14);
        when(responseSpec.entity(SampleResponse.class)).thenReturn(null);

        assertThrows(
                InvalidStructuredOutputException.class,
                () -> service.generate(
                        "system prompt",
                        "user prompt",
                        SampleResponse.class,
                        CONTEXT));

        verify(usageLoggingService).record(
                eq(CONTEXT),
                eq("groq-model-v1"),
                eq(10),
                eq(4),
                eq(14),
                longThat(duration -> duration >= 0),
                eq(AiUsageStatus.FAILED),
                eq("INVALID_STRUCTURED_OUTPUT"));
    }

    @Test
    void usagePersistenceFailureDoesNotMaskSuccessfulModelResponse() {
        SampleResponse expected = new SampleResponse("valid");
        when(responseSpec.entity(SampleResponse.class)).thenReturn(expected);

        doThrow(new IllegalStateException("DATABASE_FAILURE_DETAIL"))
                .when(usageLoggingService)
                .record(
                        any(AiUsageContext.class),
                        anyString(),
                        any(),
                        any(),
                        any(),
                        anyLong(),
                        any(AiUsageStatus.class),
                        any());

        SampleResponse actual = service.generate(
                "system prompt",
                "user prompt",
                SampleResponse.class,
                CONTEXT);

        assertSame(expected, actual);
    }

    @Test
    void usagePersistenceFailureDoesNotMaskProviderFailure() {
        when(requestSpec.call()).thenThrow(
                new IllegalStateException("SECRET_PROVIDER_RESPONSE"));

        doThrow(new IllegalStateException("DATABASE_FAILURE_DETAIL"))
                .when(usageLoggingService)
                .record(
                        any(AiUsageContext.class),
                        anyString(),
                        any(),
                        any(),
                        any(),
                        anyLong(),
                        any(AiUsageStatus.class),
                        any());

        AiProviderCallException exception = assertThrows(
                AiProviderCallException.class,
                () -> service.generate(
                        "system prompt",
                        "user prompt",
                        SampleResponse.class,
                        CONTEXT));

        assertEquals("AI provider call failed.", exception.getMessage());
    }

    private void stubProviderUsage(
            String model,
            int promptTokens,
            int completionTokens,
            int totalTokens) {

        ChatResponse chatResponse = mock(ChatResponse.class);
        ChatResponseMetadata metadata = mock(ChatResponseMetadata.class);
        Usage usage = mock(Usage.class);

        when(responseSpec.chatResponse()).thenReturn(chatResponse);
        when(chatResponse.getMetadata()).thenReturn(metadata);
        when(metadata.getModel()).thenReturn(model);
        when(metadata.getUsage()).thenReturn(usage);

        when(usage.getPromptTokens()).thenReturn(promptTokens);
        when(usage.getCompletionTokens()).thenReturn(completionTokens);
        when(usage.getTotalTokens()).thenReturn(totalTokens);
    }

    private record SampleResponse(String value) { }
}