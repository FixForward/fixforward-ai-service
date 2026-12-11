package com.fixforward.ai.dto;

import java.util.UUID;

public record ProductPassportAssistantResponse(
        UUID productId,
        String answer,
        boolean productDataRetrieved,
        boolean grounded,
        String disclaimer) {
}
