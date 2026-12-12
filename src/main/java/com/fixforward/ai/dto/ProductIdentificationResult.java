package com.fixforward.ai.dto;

import java.util.List;

public record ProductIdentificationResult(
        String category,
        String brand,
        String model,
        double confidence,
        String visualDescription,
        List<String> visibleEvidence,
        List<String> alternatives,
        List<String> caveats) {
}
