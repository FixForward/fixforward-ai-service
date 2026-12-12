package com.fixforward.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record FaultDiagnosisRequest(
        @NotNull UUID repairRequestId,
        @NotBlank @Size(max = 120) String productCategory,
        @Size(max = 120) String productBrand,
        @Size(max = 120) String productModel,
        @NotBlank @Size(max = 2000) String faultDescription,
        @Size(max = 12) List<@NotBlank @Size(max = 300) String> symptoms,
        @Size(max = 12) List<@NotBlank @Size(max = 100) String> errorCodes) {
}
