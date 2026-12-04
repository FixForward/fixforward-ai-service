package com.fixforward.ai.repository;

import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.enums.AiTaskType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AiTaskRepository extends JpaRepository<AiTask, UUID> {

    Optional<AiTask> findByRepairRequestIdAndTaskType(
            UUID repairRequestId,
            AiTaskType taskType);

    boolean existsByRepairRequestIdAndTaskType(
            UUID repairRequestId,
            AiTaskType taskType);
}