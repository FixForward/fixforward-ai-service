package com.fixforward.ai.dto;
import java.util.List;
import java.util.UUID;
public record MaintenanceRecommendationResponse(UUID productId,String answer,
        List<MaintenanceRecordSummary> recordsUsed,boolean grounded,String disclaimer) {}
