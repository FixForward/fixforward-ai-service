package com.fixforward.ai.repository;

import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.enums.AiTaskType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AiTaskRepository extends JpaRepository<AiTask, UUID> {

    Optional<AiTask> findByRepairRequestIdAndTaskType(
            UUID repairRequestId,
            AiTaskType taskType);

    boolean existsByRepairRequestIdAndTaskType(
            UUID repairRequestId,
            AiTaskType taskType);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select task
            from AiTask task
            where task.repairRequestId = :repairRequestId
              and task.taskType = :taskType
            """)
    Optional<AiTask> findByRepairRequestIdAndTaskTypeForUpdate(
            @Param("repairRequestId") UUID repairRequestId,
            @Param("taskType") AiTaskType taskType);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select task from AiTask task where task.id = :taskId")
    Optional<AiTask> findByIdForUpdate(@Param("taskId") UUID taskId);
}