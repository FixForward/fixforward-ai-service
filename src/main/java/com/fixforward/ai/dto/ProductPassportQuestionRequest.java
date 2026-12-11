package com.fixforward.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProductPassportQuestionRequest(
        @NotBlank @Size(max = 2000) String question) {
}
