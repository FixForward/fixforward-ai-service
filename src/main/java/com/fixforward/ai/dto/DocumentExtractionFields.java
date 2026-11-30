package com.fixforward.ai.dto;

/**
 * Structured fields shared by invoice and warranty extraction.
 * Dates use ISO-8601 yyyy-MM-dd strings; purchasePrice is a decimal string
 * to avoid binary floating-point currency rounding.
 */
public record DocumentExtractionFields(
        ExtractedTextField brand,
        ExtractedTextField productCategory,
        ExtractedTextField modelNumber,
        ExtractedTextField serialNumber,
        ExtractedTextField purchaseDate,
        ExtractedTextField purchasePrice,
        ExtractedTextField currency,
        ExtractedIntegerField warrantyPeriodMonths,
        ExtractedTextField warrantyStartDate,
        ExtractedTextField warrantyEndDate,
        ExtractedTextField coverageDetails,
        ExtractedTextField exclusions) {
}
