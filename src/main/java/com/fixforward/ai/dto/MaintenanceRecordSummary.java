package com.fixforward.ai.dto;
import java.time.LocalDateTime;
public record MaintenanceRecordSummary(String historyType,String description,LocalDateTime recordedAt) {}
