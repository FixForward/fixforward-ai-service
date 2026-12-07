package com.fixforward.ai.controller;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fixforward.ai.dto.QuotationAnalysisRequest;
import com.fixforward.ai.dto.QuotationAnalysisResponse;
import com.fixforward.ai.service.QuotationAnalysisOrchestrationService;

/** Internal API for advisory analysis of provider quotations. */
@RestController
@RequestMapping(path = "/api/v1/quotation-analyses", produces = MediaType.APPLICATION_JSON_VALUE)
public class QuotationAnalysisController {

    private final QuotationAnalysisOrchestrationService analysisService;

    public QuotationAnalysisController(QuotationAnalysisOrchestrationService analysisService) {
        this.analysisService = analysisService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public QuotationAnalysisResponse analyze(@Valid @RequestBody QuotationAnalysisRequest request) {
        return analysisService.analyze(request);
    }
}
