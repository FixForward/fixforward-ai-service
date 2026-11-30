package com.fixforward.ai.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class DocumentExtractionDtoTests {

    @Test
    void requestCarriesCorrelationIdTypeAndExtractedText() {
        UUID id = UUID.randomUUID();
        DocumentExtractionRequest request = new DocumentExtractionRequest(id, DocumentExtractionType.INVOICE, "Invoice Number: FF-1001");
        assertEquals(id, request.documentId());
        assertEquals(DocumentExtractionType.INVOICE, request.documentType());
        assertEquals("Invoice Number: FF-1001", request.extractedText());
    }

    @Test
    void supportsOnlyInvoiceAndWarrantyDocumentTypes() {
        assertEquals(DocumentExtractionType.INVOICE, DocumentExtractionType.valueOf("INVOICE"));
        assertEquals(DocumentExtractionType.WARRANTY, DocumentExtractionType.valueOf("WARRANTY"));
        assertThrows(IllegalArgumentException.class, () -> DocumentExtractionType.valueOf("OTHER"));
    }

    @Test
    void responseCarriesSchemaVersionAndStructuredFields() {
        UUID id = UUID.randomUUID();
        ExtractedTextField purchaseDate = new ExtractedTextField("2026-11-30", new BigDecimal("0.98"), "Purchase Date: 30 November 2026");
        DocumentExtractionFields fields = new DocumentExtractionFields(null, null, null, null, purchaseDate, null, null, null, null, null, null, null);
        DocumentExtractionResponse response = new DocumentExtractionResponse(id, DocumentExtractionType.INVOICE, "1", fields);
        assertEquals(id, response.documentId());
        assertEquals("1", response.schemaVersion());
        assertEquals("2026-11-30", response.fields().purchaseDate().value());
    }

    @Test
    void supportsInvoiceAndWarrantyFieldSetWithoutInventingMissingValues() {
        DocumentExtractionFields fields = new DocumentExtractionFields(null, null, null, null, null, null, null, null, null, null, null, null);
        assertNotNull(fields);
        assertNull(fields.brand());
        assertNull(fields.purchaseDate());
        assertNull(fields.serialNumber());
        assertNull(fields.warrantyPeriodMonths());
        assertNull(fields.coverageDetails());
    }

    @Test
    void preservesDecimalPriceAsTextAndConfidenceAsBigDecimal() {
        ExtractedTextField price = new ExtractedTextField("25000.00", new BigDecimal("0.97"), "Invoice Amount: INR 25,000");
        assertEquals("25000.00", price.value());
        assertEquals(new BigDecimal("0.97"), price.confidence());
        assertEquals("Invoice Amount: INR 25,000", price.evidence());
    }
}
