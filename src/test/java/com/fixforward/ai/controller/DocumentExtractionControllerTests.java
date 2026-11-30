package com.fixforward.ai.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.mock;

import com.fixforward.ai.dto.DocumentExtractionFields;
import com.fixforward.ai.dto.DocumentExtractionRequest;
import com.fixforward.ai.dto.DocumentExtractionResponse;
import com.fixforward.ai.dto.DocumentExtractionType;
import com.fixforward.ai.service.DocumentExtractionOrchestrationService;

class DocumentExtractionControllerTests {

    private DocumentExtractionOrchestrationService extractionService;
    private DocumentExtractionController controller;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        extractionService = mock(DocumentExtractionOrchestrationService.class);
        controller = new DocumentExtractionController(extractionService);
    }

    @Test
    void delegatesInvoiceRequestAndReturnsResponse() {
        UUID id = UUID.randomUUID();
        DocumentExtractionRequest request = new DocumentExtractionRequest(
                id, DocumentExtractionType.INVOICE, "Invoice Number: FF-1001");
        DocumentExtractionResponse expected = new DocumentExtractionResponse(
                id, DocumentExtractionType.INVOICE, "1",
                new DocumentExtractionFields(null, null, null, null, null, null, null,
                        null, null, null, null, null));
        when(extractionService.extract(request)).thenReturn(expected);

        DocumentExtractionResponse actual = controller.extract(request);

        assertEquals(expected, actual);
        verify(extractionService).extract(request);
    }
}
