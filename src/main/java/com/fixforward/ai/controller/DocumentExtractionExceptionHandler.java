package com.fixforward.ai.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.fixforward.ai.service.AiProviderException;
import com.fixforward.ai.service.InvalidAiExtractionResponseException;

/** Provisional RFC 9457 errors; align fields/status conventions with joint J2.8 when finalised. */
@RestControllerAdvice(assignableTypes = DocumentExtractionController.class)
public class DocumentExtractionExceptionHandler {

    @ExceptionHandler(InvalidAiExtractionResponseException.class)
    public ResponseEntity<ProblemDetail> invalidModelResponse(InvalidAiExtractionResponseException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "The AI provider returned data that did not pass validation.");
        problem.setTitle("Invalid AI extraction response");
        problem.setProperty("code", "AI_EXTRACTION_INVALID");
        Throwable validationCause = exception.getCause();
        if (validationCause != null && validationCause.getMessage() != null) {
            // Validator messages contain fixed field/rule names only; never include OCR or model output.
            String reason = validationCause.getMessage();
            if (reason.length() <= 180) {
                problem.setProperty("validationReason", reason);
            }
        }
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(problem);
    }

    @ExceptionHandler(AiProviderException.class)
    public ResponseEntity<ProblemDetail> providerFailure(AiProviderException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "The AI extraction provider is temporarily unable to process this document.");
        problem.setTitle("AI extraction provider failure");
        problem.setProperty("code", "AI_PROVIDER_FAILURE");
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(problem);
    }
}
