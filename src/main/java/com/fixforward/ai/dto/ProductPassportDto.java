package com.fixforward.ai.dto;

import java.util.List;

public record ProductPassportDto(
        ProductPassportProductDto product,
        List<ProductHistoryReferenceDto> historyReferences) {
}
