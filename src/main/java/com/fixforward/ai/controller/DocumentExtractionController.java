package com.fixforward.ai.controller;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fixforward.ai.dto.DocumentExtractionRequest;
import com.fixforward.ai.dto.DocumentExtractionResponse;
import com.fixforward.ai.service.DocumentExtractionOrchestrationService;

/** Internal API called by Document Service after its customer/document ownership checks. */
@RestController
@RequestMapping(path = "/api/v1/document-extractions", produces = MediaType.APPLICATION_JSON_VALUE)
public class DocumentExtractionController {

    private final DocumentExtractionOrchestrationService extractionService;

    public DocumentExtractionController(DocumentExtractionOrchestrationService extractionService) {
        this.extractionService = extractionService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public DocumentExtractionResponse extract(@Valid @RequestBody DocumentExtractionRequest request) {
        return extractionService.extract(request);
    }
}
