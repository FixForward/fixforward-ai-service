package com.fixforward.ai.dto;

public record ProductIdentificationResponse(
        ProductIdentificationResult identification,
        boolean customerConfirmationRequired,
        String disclaimer) {
}
