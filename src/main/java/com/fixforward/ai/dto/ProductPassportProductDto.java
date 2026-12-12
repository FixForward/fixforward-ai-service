package com.fixforward.ai.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record ProductPassportProductDto(
        UUID id,
        String name,
        String description,
        String serialNumber,
        UUID categoryId,
        UUID modelId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDate warrantyStartDate,
        LocalDate warrantyEndDate,
        String warrantyProvider,
        String warrantyStatus) {
}
