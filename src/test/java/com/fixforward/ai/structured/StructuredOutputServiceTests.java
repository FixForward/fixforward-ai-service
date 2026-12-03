package com.fixforward.ai.structured;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fixforward.ai.structured.AiProviderCallException;
import com.fixforward.ai.structured.InvalidStructuredOutputException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

class StructuredOutputServiceTests {

    private ChatClient chatClient;
    private ChatClient.ChatClientRequestSpec requestSpec;
    private ChatClient.CallResponseSpec responseSpec;
    private StructuredOutputService service;

    @BeforeEach
    void setUp() {
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        responseSpec = mock(ChatClient.CallResponseSpec.class);
        service = new StructuredOutputService(chatClient);
    }

    @Test
    void mapsModelResponseToRequestedJavaType() {
        String systemPrompt = "Extract only supported invoice facts.";
        String userPrompt = "Invoice Number: FF-1001";
        SampleStructuredResponse expected = new SampleStructuredResponse("FF-1001");

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(systemPrompt)).thenReturn(requestSpec);
        when(requestSpec.user(userPrompt)).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.entity(SampleStructuredResponse.class)).thenReturn(expected);

        SampleStructuredResponse actual = service.generate(systemPrompt, userPrompt, SampleStructuredResponse.class);

        assertSame(expected, actual);
        assertEquals("FF-1001", actual.referenceNumber());
        verify(chatClient).prompt();
        verify(requestSpec).system(systemPrompt);
        verify(requestSpec).user(userPrompt);
        verify(responseSpec).entity(SampleStructuredResponse.class);
    }

    @Test
    void rejectsBlankSystemPromptBeforeCallingProvider() {
        assertThrows(IllegalArgumentException.class,
                () -> service.generate(" ", "source text", SampleStructuredResponse.class));
        verifyNoInteractions(chatClient);
    }

    @Test
    void rejectsBlankUserPromptBeforeCallingProvider() {
        assertThrows(IllegalArgumentException.class,
                () -> service.generate("system prompt", "  ", SampleStructuredResponse.class));
        verifyNoInteractions(chatClient);
    }

    @Test
    void rejectsNullResponseTypeBeforeCallingProvider() {
        assertThrows(IllegalArgumentException.class,
                () -> service.generate("system prompt", "user prompt", null));
        verifyNoInteractions(chatClient);
    }

    @Test
    void rejectsEmptyStructuredResponse() {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system("system prompt")).thenReturn(requestSpec);
        when(requestSpec.user("user prompt")).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.entity(SampleStructuredResponse.class)).thenReturn(null);

        assertThrows(InvalidStructuredOutputException.class,
                () -> service.generate("system prompt", "user prompt", SampleStructuredResponse.class));
    }

    @Test
    void wrapsProviderInvocationFailureAsProviderCallException() {
        IllegalStateException providerCause =
                new IllegalStateException("raw provider detail");

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system("system prompt")).thenReturn(requestSpec);
        when(requestSpec.user("user prompt")).thenReturn(requestSpec);
        when(requestSpec.call()).thenThrow(providerCause);

        AiProviderCallException exception = assertThrows(
                AiProviderCallException.class,
                () -> service.generate(
                        "system prompt",
                        "user prompt",
                        SampleStructuredResponse.class));

        assertEquals("AI provider call failed.", exception.getMessage());
        assertSame(providerCause, exception.getCause());
    }

    @Test
    void wrapsResponseConversionFailureAsInvalidStructuredOutput() {
        IllegalArgumentException conversionCause =
                new IllegalArgumentException("raw conversion detail");

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system("system prompt")).thenReturn(requestSpec);
        when(requestSpec.user("user prompt")).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.entity(SampleStructuredResponse.class))
                .thenThrow(conversionCause);

        InvalidStructuredOutputException exception = assertThrows(
                InvalidStructuredOutputException.class,
                () -> service.generate(
                        "system prompt",
                        "user prompt",
                        SampleStructuredResponse.class));

        assertSame(conversionCause, exception.getCause());
    }
    private record SampleStructuredResponse(String referenceNumber) { }
}
