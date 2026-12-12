package com.fixforward.ai.dto;
import java.time.Instant;
public record RepairProgressEventDto(String previousStatus, String newStatus, Instant occurredAt) {}
