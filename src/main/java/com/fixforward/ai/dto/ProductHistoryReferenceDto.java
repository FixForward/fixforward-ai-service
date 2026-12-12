package com.fixforward.ai.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record ProductHistoryReferenceDto(
        UUID id,
        UUID productId,
        String historyType,
        UUID referenceId,
        String sourceService,
        String description,
        LocalDateTime recordedAt) {
}
