package com.fixforward.ai.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.json.JsonMapper;

import com.fixforward.ai.dto.DocumentExtractionRequest;
import com.fixforward.ai.dto.DocumentExtractionResponse;

/**
 * Persists idempotent extraction results in the service database. The unique-key
 * insert serializes concurrent duplicate requests across application instances.
 */
@Service
public class DocumentExtractionIdempotencyService {
    private static final int MAX_TEXT_BYTES = 1_048_576;

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;
    private final DocumentExtractionOrchestrationService extractionService;

    public DocumentExtractionIdempotencyService(
            JdbcTemplate jdbcTemplate,
            JsonMapper jsonMapper,
            DocumentExtractionOrchestrationService extractionService) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
        this.extractionService = extractionService;
    }

    @Transactional
    public DocumentExtractionResponse extract(
            DocumentExtractionRequest request, String suppliedKey, String correlationId) {
        validateRequest(request, suppliedKey, correlationId);
        String expectedKey = computeIdempotencyKey(request);
        if (!MessageDigest.isEqual(
                expectedKey.getBytes(StandardCharsets.US_ASCII),
                suppliedKey.getBytes(StandardCharsets.US_ASCII))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Idempotency-Key does not match the extraction payload.");
        }

        int inserted = jdbcTemplate.update("""
                INSERT INTO ai_document_extraction_idempotency
                    (idempotency_key, document_id, document_type, request_sha256, status)
                VALUES (?, ?, ?, ?, 'PROCESSING')
                ON CONFLICT (idempotency_key) DO NOTHING
                """,
                suppliedKey, request.documentId(), request.documentType().name(), expectedKey);

        if (inserted == 0) {
            Map<String, Object> row = jdbcTemplate.queryForMap("""
                    SELECT document_id, document_type, request_sha256, status, response_json
                    FROM ai_document_extraction_idempotency
                    WHERE idempotency_key = ?
                    FOR UPDATE
                    """, suppliedKey);
            boolean samePayload = Objects.equals(row.get("document_id").toString(), request.documentId().toString())
                    && Objects.equals(row.get("document_type").toString(), request.documentType().name())
                    && Objects.equals(row.get("request_sha256").toString(), expectedKey);
            if (!samePayload) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Idempotency-Key was already used for a different extraction payload.");
            }
            if ("COMPLETED".equals(row.get("status")) && row.get("response_json") != null) {
                try {
                    return jsonMapper.readValue(row.get("response_json").toString(),
                            DocumentExtractionResponse.class);
                } catch (Exception exception) {
                    throw new IllegalStateException("Stored extraction response could not be read.", exception);
                }
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An extraction with this Idempotency-Key is still processing.");
        }

        DocumentExtractionResponse response;
        try (MDC.MDCCloseable ignored = MDC.putCloseable("correlationId", correlationId)) {
            response = extractionService.extract(request);
        }
        final String responseJson;
        try {
            responseJson = jsonMapper.writeValueAsString(response);
        } catch (Exception exception) {
            throw new IllegalStateException("Extraction response could not be stored.", exception);
        }
        jdbcTemplate.update("""
                UPDATE ai_document_extraction_idempotency
                SET status = 'COMPLETED', response_json = ?
                WHERE idempotency_key = ?
                """, responseJson, suppliedKey);
        return response;
    }

    static String computeIdempotencyKey(DocumentExtractionRequest request) {
        try {
            String textSha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(request.extractedText().getBytes(StandardCharsets.UTF_8)));
            String canonical = request.documentId() + "|" + request.documentType() + "|" + textSha256;
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private void validateRequest(DocumentExtractionRequest request, String key, String correlationId) {
        if (request == null || request.documentId() == null || request.documentType() == null
                || request.extractedText() == null || request.extractedText().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A complete extraction request is required.");
        }
        if (request.extractedText().getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "OCR text exceeds the 1 MiB structured-extraction limit.");
        }
        if (key == null || !key.matches("[0-9a-f]{64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key must be a SHA-256 hex value.");
        }
        if (correlationId == null || correlationId.isBlank()
                || correlationId.length() > 128 || !correlationId.matches("[\\x21-\\x7E]+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "X-Correlation-ID is invalid.");
        }
    }
}
