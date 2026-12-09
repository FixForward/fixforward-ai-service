package com.fixforward.ai.controller;

import com.fixforward.ai.service.AiProviderException;
import com.fixforward.ai.service.InvalidAiLifecycleExplanationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = LifecycleExplanationController.class)
public class LifecycleExplanationExceptionHandler {

    @ExceptionHandler(AiProviderException.class)
    public ResponseEntity<ProblemDetail> providerFailure(AiProviderException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_GATEWAY, "The AI lifecycle explanation provider is temporarily unavailable.");
        problem.setTitle("AI provider failure");
        problem.setProperty("code", "AI_PROVIDER_FAILURE");
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(problem);
    }

    @ExceptionHandler(InvalidAiLifecycleExplanationException.class)
    public ResponseEntity<ProblemDetail> invalidResponse(
            InvalidAiLifecycleExplanationException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_GATEWAY, "The AI provider returned an incomplete lifecycle explanation.");
        problem.setTitle("Invalid lifecycle explanation");
        problem.setProperty("code", "AI_LIFECYCLE_EXPLANATION_INVALID");
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(problem);
    }
}
