package com.fixforward.ai.dto;
import java.util.List;
public record MaintenanceHistoryContext(String productName,List<MaintenanceRecordSummary> records) {}
