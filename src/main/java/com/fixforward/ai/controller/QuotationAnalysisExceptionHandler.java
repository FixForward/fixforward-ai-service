package com.fixforward.ai.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.fixforward.ai.service.AiProviderException;
import com.fixforward.ai.service.InvalidAiQuotationAnalysisException;

@RestControllerAdvice(assignableTypes = QuotationAnalysisController.class)
public class QuotationAnalysisExceptionHandler {

    @ExceptionHandler(InvalidAiQuotationAnalysisException.class)
    public ResponseEntity<ProblemDetail> invalidResponse(InvalidAiQuotationAnalysisException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_GATEWAY, "The AI provider returned an incomplete quotation analysis.");
        problem.setTitle("Invalid quotation analysis");
        problem.setProperty("code", "AI_QUOTATION_ANALYSIS_INVALID");
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(problem);
    }

    @ExceptionHandler(AiProviderException.class)
    public ResponseEntity<ProblemDetail> providerFailure(AiProviderException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_GATEWAY, "The AI quotation analysis provider is temporarily unavailable.");
        problem.setTitle("AI provider failure");
        problem.setProperty("code", "AI_PROVIDER_FAILURE");
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(problem);
    }
}
