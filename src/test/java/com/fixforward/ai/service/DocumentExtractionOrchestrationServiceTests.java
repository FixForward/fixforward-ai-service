package com.fixforward.ai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.mock;

import com.fixforward.ai.dto.DocumentExtractionFields;
import com.fixforward.ai.dto.DocumentExtractionRequest;
import com.fixforward.ai.dto.DocumentExtractionResponse;
import com.fixforward.ai.dto.DocumentExtractionType;
import com.fixforward.ai.prompt.DocumentExtractionPromptService;
import com.fixforward.ai.structured.StructuredOutputService;
import com.fixforward.ai.validation.DocumentExtractionResponseValidator;

class DocumentExtractionOrchestrationServiceTests {

    private DocumentExtractionPromptService promptService;
    private StructuredOutputService structuredOutputService;
    private DocumentExtractionResponseValidator responseValidator;
    private DocumentExtractionOrchestrationService service;

    private UUID documentId;
    private DocumentExtractionFields fields;
    private String source;

    @BeforeEach
    void setUp() {
        promptService = mock(DocumentExtractionPromptService.class);
        structuredOutputService = mock(StructuredOutputService.class);
        responseValidator = mock(DocumentExtractionResponseValidator.class);
        service = new DocumentExtractionOrchestrationService(promptService, structuredOutputService, responseValidator);
        documentId = UUID.randomUUID();
        source = "Purchase Date: 2026-11-30";
        fields = new DocumentExtractionFields(null, null, null, null, null, null,
                null, null, null, null, null, null);
    }

    @Test
    void invoiceUsesInvoicePromptAndReturnsCorrelatedResponse() {
        DocumentExtractionRequest request = new DocumentExtractionRequest(
                documentId, DocumentExtractionType.INVOICE, source);
        when(promptService.renderInvoiceSystemPrompt()).thenReturn("invoice-system");
        when(promptService.buildInvoiceUserPrompt(source)).thenReturn("invoice-user");
        when(structuredOutputService.generate(org.mockito.ArgumentMatchers.eq("invoice-system"), org.mockito.ArgumentMatchers.eq("invoice-user"), org.mockito.ArgumentMatchers.eq(DocumentExtractionFields.class), org.mockito.ArgumentMatchers.any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenReturn(fields);

        DocumentExtractionResponse response = service.extract(request);

        assertEquals(documentId, response.documentId());
        assertEquals(DocumentExtractionType.INVOICE, response.documentType());
        assertEquals("1", response.schemaVersion());
        assertEquals(fields, response.fields());
        verify(responseValidator).validate(response, request);
    }

    @Test
    void warrantyUsesWarrantyPrompt() {
        DocumentExtractionRequest request = new DocumentExtractionRequest(
                documentId, DocumentExtractionType.WARRANTY, source);
        when(promptService.renderWarrantySystemPrompt()).thenReturn("warranty-system");
        when(promptService.buildWarrantyUserPrompt(source)).thenReturn("warranty-user");
        when(structuredOutputService.generate(org.mockito.ArgumentMatchers.eq("warranty-system"), org.mockito.ArgumentMatchers.eq("warranty-user"), org.mockito.ArgumentMatchers.eq(DocumentExtractionFields.class), org.mockito.ArgumentMatchers.any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenReturn(fields);

        DocumentExtractionResponse response = service.extract(request);

        assertEquals(DocumentExtractionType.WARRANTY, response.documentType());
        verify(responseValidator).validate(response, request);
    }

    @Test
    void nullRequestIsRejectedBeforePromptOrModelCall() {
        assertThrows(IllegalArgumentException.class, () -> service.extract(null));
        verifyNoInteractions(promptService, structuredOutputService, responseValidator);
    }

    @Test
    void blankOcrTextIsRejectedBeforePromptOrModelCall() {
        DocumentExtractionRequest request = new DocumentExtractionRequest(
                documentId, DocumentExtractionType.INVOICE, "  ");
        assertThrows(IllegalArgumentException.class, () -> service.extract(request));
        verifyNoInteractions(promptService, structuredOutputService, responseValidator);
    }

    @Test
    void modelFailureIsWrappedWithoutSourceText() {
        DocumentExtractionRequest request = new DocumentExtractionRequest(
                documentId, DocumentExtractionType.INVOICE, source);
        when(promptService.renderInvoiceSystemPrompt()).thenReturn("invoice-system");
        when(promptService.buildInvoiceUserPrompt(source)).thenReturn("invoice-user");
        when(structuredOutputService.generate(org.mockito.ArgumentMatchers.eq("invoice-system"), org.mockito.ArgumentMatchers.eq("invoice-user"), org.mockito.ArgumentMatchers.eq(DocumentExtractionFields.class), org.mockito.ArgumentMatchers.any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenThrow(new IllegalStateException("provider error"));

        AiProviderException exception = assertThrows(AiProviderException.class, () -> service.extract(request));
        org.junit.jupiter.api.Assertions.assertFalse(exception.getMessage().contains(source));
    }

    @Test
    void validatorFailureIsReturnedAsInvalidAiResponse() {
        DocumentExtractionRequest request = new DocumentExtractionRequest(
                documentId, DocumentExtractionType.INVOICE, source);
        when(promptService.renderInvoiceSystemPrompt()).thenReturn("invoice-system");
        when(promptService.buildInvoiceUserPrompt(source)).thenReturn("invoice-user");
        when(structuredOutputService.generate(org.mockito.ArgumentMatchers.eq("invoice-system"), org.mockito.ArgumentMatchers.eq("invoice-user"), org.mockito.ArgumentMatchers.eq(DocumentExtractionFields.class), org.mockito.ArgumentMatchers.any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenReturn(fields);
        doThrow(new IllegalArgumentException("not grounded"))
                .when(responseValidator).validate(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(request));

        assertThrows(InvalidAiExtractionResponseException.class, () -> service.extract(request));
    }
}
