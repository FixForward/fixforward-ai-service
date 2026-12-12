package com.fixforward.ai.dto;
import java.util.List;
import java.util.UUID;
public record RepairProgressAssistantResponse(UUID repairJobId, String answer,
        List<RepairProgressEventDto> statusHistory, boolean grounded, String disclaimer) {}
