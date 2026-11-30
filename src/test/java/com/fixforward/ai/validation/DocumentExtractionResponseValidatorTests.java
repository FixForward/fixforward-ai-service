package com.fixforward.ai.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fixforward.ai.dto.DocumentExtractionFields;
import com.fixforward.ai.dto.DocumentExtractionRequest;
import com.fixforward.ai.dto.DocumentExtractionResponse;
import com.fixforward.ai.dto.DocumentExtractionType;
import com.fixforward.ai.dto.ExtractedIntegerField;
import com.fixforward.ai.dto.ExtractedTextField;

class DocumentExtractionResponseValidatorTests {
    private static final String SOURCE = "Brand: Example Brand\nProduct: Washing Machine\\nModel: WM-100\\nPurchase Date: 30 November 2026\\nInvoice Amount: INR 25,000\\nCurrency: INR\\nWarranty: 24 Months\\nCoverage Start Date: 30 November 2026\\nCoverage End Date: 29 November 2028\\nCoverage: Motor and electrical components\\nExclusions: Physical damage";
    private Validator beanValidator;
    private DocumentExtractionResponseValidator validator;
    private UUID documentId;
    private DocumentExtractionRequest request;

    @BeforeEach
    void setUp() {
        beanValidator = Validation.buildDefaultValidatorFactory().getValidator();
        validator = new DocumentExtractionResponseValidator(beanValidator);
        documentId = UUID.randomUUID();
        request = new DocumentExtractionRequest(documentId, DocumentExtractionType.INVOICE, SOURCE);
    }

    @Test
    void acceptsResponseWithMatchingContextAndSourceEvidence() {
        assertDoesNotThrow(() -> validator.validate(validResponse(), request));
    }

    @Test
    void acceptsNullValuesWhenNoEvidenceOrConfidenceIsClaimed() {
        DocumentExtractionFields fields = new DocumentExtractionFields(null, null, null, null, null, null, null, null, null, null, null, null);
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "1", fields);
        assertDoesNotThrow(() -> validator.validate(response, request));
    }

    @Test
    void rejectsNullResponse() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(null, request));
    }

    @Test
    void rejectsMismatchedDocumentId() {
        DocumentExtractionResponse response = new DocumentExtractionResponse(UUID.randomUUID(), DocumentExtractionType.INVOICE, "1", validFields());
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsMismatchedDocumentType() {
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.WARRANTY, "1", validFields());
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsUnsupportedSchemaVersion() {
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "2", validFields());
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsConfidenceOutsideZeroToOne() {
        ExtractedTextField bad = new ExtractedTextField("Example Brand", new BigDecimal("1.01"), "Brand: Example Brand");
        DocumentExtractionFields fields = new DocumentExtractionFields(bad, null, null, null, null, null, null, null, null, null, null, null);
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "1", fields);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsEvidenceNotContainedInSourceOcrText() {
        ExtractedTextField bad = new ExtractedTextField("Example Brand", new BigDecimal("0.9"), "Brand: Imaginary Brand");
        DocumentExtractionFields fields = new DocumentExtractionFields(bad, null, null, null, null, null, null, null, null, null, null, null);
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "1", fields);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsPopulatedValueWithoutConfidenceOrEvidence() {
        ExtractedTextField bad = new ExtractedTextField("Example Brand", null, null);
        DocumentExtractionFields fields = new DocumentExtractionFields(bad, null, null, null, null, null, null, null, null, null, null, null);
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "1", fields);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsInvalidIsoDate() {
        ExtractedTextField bad = new ExtractedTextField("30-11-2026", new BigDecimal("0.9"), "Purchase Date: 30 November 2026");
        DocumentExtractionFields fields = new DocumentExtractionFields(null, null, null, null, bad, null, null, null, null, null, null, null);
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "1", fields);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsNegativeOrNonNumericPurchasePrice() {
        ExtractedTextField negative = new ExtractedTextField("-10", new BigDecimal("0.9"), "Invoice Amount: INR 25,000");
        DocumentExtractionFields fields = new DocumentExtractionFields(null, null, null, null, null, negative, null, null, null, null, null, null);
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "1", fields);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsMalformedCurrencyCode() {
        ExtractedTextField bad = new ExtractedTextField("rupees", new BigDecimal("0.9"), "Currency: INR");
        DocumentExtractionFields fields = new DocumentExtractionFields(null, null, null, null, null, null, bad, null, null, null, null, null);
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "1", fields);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsNonPositiveWarrantyPeriod() {
        ExtractedIntegerField bad = new ExtractedIntegerField(0, new BigDecimal("0.9"), "Warranty: 24 Months");
        DocumentExtractionFields fields = new DocumentExtractionFields(null, null, null, null, null, null, null, bad, null, null, null, null);
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "1", fields);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsWarrantyEndBeforeStart() {
        ExtractedTextField start = new ExtractedTextField("2028-11-29", new BigDecimal("0.9"), "Coverage Start Date: 30 November 2026");
        ExtractedTextField end = new ExtractedTextField("2026-11-30", new BigDecimal("0.9"), "Coverage End Date: 29 November 2028");
        DocumentExtractionFields fields = new DocumentExtractionFields(null, null, null, null, null, null, null, null, start, end, null, null);
        DocumentExtractionResponse response = new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "1", fields);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(response, request));
    }

    @Test
    void rejectsNullOriginalRequest() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(validResponse(), null));
    }

    private DocumentExtractionResponse validResponse() {
        return new DocumentExtractionResponse(documentId, DocumentExtractionType.INVOICE, "1", validFields());
    }

    private DocumentExtractionFields validFields() {
        return new DocumentExtractionFields(
                text("Example Brand", "Brand: Example Brand"),
                text("Washing Machine", "Product: Washing Machine"),
                text("WM-100", "Model: WM-100"),
                null,
                text("2026-11-30", "Purchase Date: 30 November 2026"),
                text("25000.00", "Invoice Amount: INR 25,000"),
                text("INR", "Currency: INR"),
                new ExtractedIntegerField(24, new BigDecimal("0.95"), "Warranty: 24 Months"),
                text("2026-11-30", "Coverage Start Date: 30 November 2026"),
                text("2028-11-29", "Coverage End Date: 29 November 2028"),
                text("Motor and electrical components", "Coverage: Motor and electrical components"),
                text("Physical damage", "Exclusions: Physical damage"));
    }

    private ExtractedTextField text(String value, String evidence) {
        return new ExtractedTextField(value, new BigDecimal("0.95"), evidence);
    }
}
