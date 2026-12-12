package com.fixforward.ai.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
public record RepairProgressQuestionRequest(@NotBlank @Size(max = 1500) String question) {}
