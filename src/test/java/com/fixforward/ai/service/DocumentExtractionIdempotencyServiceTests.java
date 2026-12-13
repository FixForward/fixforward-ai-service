package com.fixforward.ai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fixforward.ai.dto.DocumentExtractionRequest;
import com.fixforward.ai.dto.DocumentExtractionType;

class DocumentExtractionIdempotencyServiceTests {

    @Test
    void keyIsStableAndDerivedFromDocumentTypeAndOcrText() {
        UUID documentId = UUID.fromString("889f5a33-f5bf-4a9d-9c4c-a83e2df821bd");
        DocumentExtractionRequest original =
                new DocumentExtractionRequest(documentId, DocumentExtractionType.INVOICE, "invoice text");
        DocumentExtractionRequest repeat =
                new DocumentExtractionRequest(documentId, DocumentExtractionType.INVOICE, "invoice text");

        String key = DocumentExtractionIdempotencyService.computeIdempotencyKey(original);

        assertEquals(key, DocumentExtractionIdempotencyService.computeIdempotencyKey(repeat));
        assertTrue(key.matches("[0-9a-f]{64}"));
        assertNotEquals(key, DocumentExtractionIdempotencyService.computeIdempotencyKey(
                new DocumentExtractionRequest(documentId, DocumentExtractionType.WARRANTY, "invoice text")));
        assertNotEquals(key, DocumentExtractionIdempotencyService.computeIdempotencyKey(
                new DocumentExtractionRequest(documentId, DocumentExtractionType.INVOICE, "changed OCR text")));
        assertNotEquals(key, DocumentExtractionIdempotencyService.computeIdempotencyKey(
                new DocumentExtractionRequest(UUID.randomUUID(), DocumentExtractionType.INVOICE, "invoice text")));
    }
}
