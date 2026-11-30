package com.fixforward.ai.validation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;

import com.fixforward.ai.dto.DocumentExtractionFields;
import com.fixforward.ai.dto.DocumentExtractionRequest;
import com.fixforward.ai.dto.DocumentExtractionResponse;
import com.fixforward.ai.dto.ExtractedIntegerField;
import com.fixforward.ai.dto.ExtractedTextField;

import java.util.Set;

/**
 * Validates K3.14 invoice/warranty AI output before another service can use it.
 * AI output remains advisory and must still be confirmed by the customer.
 * Evidence is checked against the exact OCR text supplied with the request.
 */
@Service
public class DocumentExtractionResponseValidator {

    private static final String SUPPORTED_SCHEMA_VERSION = "1";
    private static final Pattern CURRENCY_CODE = Pattern.compile("[A-Z]{3}");
    private final Validator beanValidator;

    public DocumentExtractionResponseValidator(Validator beanValidator) {
        this.beanValidator = beanValidator;
    }

    /**
     * Validates correlation, document type, schema, field formats, confidence and evidence.
     *
     * @param response typed AI response
     * @param request original request used for this extraction
     * @throws IllegalArgumentException when any response invariant is violated
     */
    public void validate(DocumentExtractionResponse response, DocumentExtractionRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Original extraction request must not be null.");
        }
        if (request.documentId() == null || request.documentType() == null
                || request.extractedText() == null || request.extractedText().isBlank()) {
            throw new IllegalArgumentException("Original extraction request is incomplete.");
        }
        if (response == null) {
            throw new IllegalArgumentException("AI extraction response must not be null.");
        }
        Set<ConstraintViolation<DocumentExtractionResponse>> violations = beanValidator.validate(response);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException("AI extraction response is missing required fields.");
        }
        if (!request.documentId().equals(response.documentId())) {
            throw new IllegalArgumentException("AI response document ID does not match the request.");
        }
        if (request.documentType() != response.documentType()) {
            throw new IllegalArgumentException("AI response document type does not match the request.");
        }
        if (!SUPPORTED_SCHEMA_VERSION.equals(response.schemaVersion())) {
            throw new IllegalArgumentException("AI response schema version is not supported.");
        }

        DocumentExtractionFields fields = response.fields();
        String sourceText = normalize(request.extractedText());
        validateText("brand", fields.brand(), sourceText);
        validateText("productCategory", fields.productCategory(), sourceText);
        validateText("modelNumber", fields.modelNumber(), sourceText);
        validateText("serialNumber", fields.serialNumber(), sourceText);
        validateText("purchaseDate", fields.purchaseDate(), sourceText);
        validateText("purchasePrice", fields.purchasePrice(), sourceText);
        validateText("currency", fields.currency(), sourceText);
        validateInteger("warrantyPeriodMonths", fields.warrantyPeriodMonths(), sourceText);
        validateText("warrantyStartDate", fields.warrantyStartDate(), sourceText);
        validateText("warrantyEndDate", fields.warrantyEndDate(), sourceText);
        validateText("coverageDetails", fields.coverageDetails(), sourceText);
        validateText("exclusions", fields.exclusions(), sourceText);

        validateIsoDate("purchaseDate", fields.purchaseDate());
        validateIsoDate("warrantyStartDate", fields.warrantyStartDate());
        validateIsoDate("warrantyEndDate", fields.warrantyEndDate());
        validatePrice(fields.purchasePrice());
        validateCurrency(fields.currency());
        validateWarrantyDateOrder(fields.warrantyStartDate(), fields.warrantyEndDate());
    }

    private void validateText(String name, ExtractedTextField field, String normalizedSource) {
        if (field == null) {
            return;
        }
        if (field.value() == null) {
            if (field.confidence() != null || field.evidence() != null) {
                throw new IllegalArgumentException(name + " has confidence/evidence without a value.");
            }
            return;
        }
        if (field.value().isBlank()) {
            throw new IllegalArgumentException(name + " must be null rather than blank when absent.");
        }
        validateConfidence(name, field.confidence());
        validateEvidence(name, field.evidence(), normalizedSource);
    }

    private void validateInteger(String name, ExtractedIntegerField field, String normalizedSource) {
        if (field == null) {
            return;
        }
        if (field.value() == null) {
            if (field.confidence() != null || field.evidence() != null) {
                throw new IllegalArgumentException(name + " has confidence/evidence without a value.");
            }
            return;
        }
        if (field.value() <= 0) {
            throw new IllegalArgumentException(name + " must be a positive number of months.");
        }
        validateConfidence(name, field.confidence());
        validateEvidence(name, field.evidence(), normalizedSource);
    }

    private void validateConfidence(String name, BigDecimal confidence) {
        if (confidence == null || confidence.compareTo(BigDecimal.ZERO) < 0
                || confidence.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException(name + " confidence must be between 0 and 1.");
        }
    }

    private void validateEvidence(String name, String evidence, String normalizedSource) {
        if (evidence == null || evidence.isBlank()) {
            throw new IllegalArgumentException(name + " must include source evidence.");
        }
        if (!normalizedSource.contains(normalize(evidence))) {
            throw new IllegalArgumentException(name + " evidence is not present in the supplied OCR text.");
        }
    }

    private void validateIsoDate(String name, ExtractedTextField field) {
        if (field == null || field.value() == null) {
            return;
        }
        try {
            LocalDate.parse(field.value());
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(name + " must use ISO yyyy-MM-dd format.");
        }
    }

    private void validatePrice(ExtractedTextField field) {
        if (field == null || field.value() == null) {
            return;
        }
        try {
            if (new BigDecimal(field.value()).compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("purchasePrice must not be negative.");
            }
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("purchasePrice must be a decimal numeric string.");
        }
    }

    private void validateCurrency(ExtractedTextField field) {
        if (field != null && field.value() != null
                && !CURRENCY_CODE.matcher(field.value()).matches()) {
            throw new IllegalArgumentException("currency must be a three-letter uppercase code.");
        }
    }

    private void validateWarrantyDateOrder(ExtractedTextField start, ExtractedTextField end) {
        if (start == null || end == null || start.value() == null || end.value() == null) {
            return;
        }
        if (LocalDate.parse(end.value()).isBefore(LocalDate.parse(start.value()))) {
            throw new IllegalArgumentException("warrantyEndDate must not precede warrantyStartDate.");
        }
    }

    private String normalize(String text) {
        return text == null ? "" : text.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
