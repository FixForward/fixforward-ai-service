package com.fixforward.ai.repository;

import com.fixforward.ai.domain.entity.RepairAssessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RepairAssessmentRepository
        extends JpaRepository<RepairAssessment, UUID> {

    Optional<RepairAssessment> findByAiTask_Id(UUID aiTaskId);
}