package com.fixforward.ai.controller;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.ai.dto.DocumentExtractionRequest;
import com.fixforward.ai.dto.DocumentExtractionResponse;
import com.fixforward.ai.service.DocumentExtractionOrchestrationService;

/** Internal API called by Document Service after its customer/document ownership checks. */
@RestController
@RequestMapping(path = "/api/v1/document-extractions", produces = MediaType.APPLICATION_JSON_VALUE)
public class DocumentExtractionController {

    private final DocumentExtractionOrchestrationService extractionService;
    private final com.fixforward.ai.service.DocumentExtractionIdempotencyService idempotencyService;

    public DocumentExtractionController(DocumentExtractionOrchestrationService extractionService) {
        this(extractionService, null);
    }

    @Autowired
    public DocumentExtractionController(
            DocumentExtractionOrchestrationService extractionService,
            com.fixforward.ai.service.DocumentExtractionIdempotencyService idempotencyService) {
        this.extractionService = extractionService;
        this.idempotencyService = idempotencyService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public DocumentExtractionResponse extract(
            @Valid @RequestBody DocumentExtractionRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(name = "X-Correlation-ID", required = false) String correlationId) {
        if (idempotencyService == null) {
            return extractionService.extract(request);
        }
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = java.util.UUID.randomUUID().toString();
        }
        return idempotencyService.extract(request, idempotencyKey, correlationId);
    }

    /** Compatibility helper for unit tests and direct controller callers. */
    public DocumentExtractionResponse extract(DocumentExtractionRequest request) {
        return extractionService.extract(request);
    }
}
