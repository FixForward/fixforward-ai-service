package com.fixforward.ai.repository;

import com.fixforward.ai.domain.entity.AiUsageLog;
import com.fixforward.ai.domain.enums.AiUsageStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Persistence queries for AI model invocation usage records.
 */
@Repository
public interface AiUsageLogRepository
        extends JpaRepository<AiUsageLog, UUID> {

    List<AiUsageLog> findByCorrelationIdOrderByCreatedAtAsc(
            UUID correlationId);

    List<AiUsageLog> findByAiTaskIdOrderByCreatedAtAsc(
            UUID aiTaskId);

    long countByStatus(AiUsageStatus status);
}