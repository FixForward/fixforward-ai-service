package com.fixforward.ai.domain.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Stores one validated structured repair assessment for an AI task.
 *
 * The payload is JSONB so that the assessment schema can evolve
 * independently while remaining explicitly versioned.
 *
 * Only validated assessment output should be persisted here.
 */
@Entity
@Table(name = "repair_assessments")
public class RepairAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "ai_task_id",
            nullable = false,
            unique = true
    )
    private AiTask aiTask;

    @Column(
            name = "schema_version",
            nullable = false,
            length = 32
    )
    private String schemaVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(
            name = "assessment_payload",
            nullable = false,
            columnDefinition = "jsonb"
    )
    private JsonNode assessmentPayload;

    @Column(
            name = "generated_at",
            nullable = false
    )
    private Instant generatedAt;

    @CreationTimestamp
    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    protected RepairAssessment() {
        // Required by JPA.
    }

    public RepairAssessment(
            AiTask aiTask,
            String schemaVersion,
            JsonNode assessmentPayload,
            Instant generatedAt) {

        if (aiTask == null) {
            throw new IllegalArgumentException(
                    "AI task must not be null.");
        }

        if (schemaVersion == null
                || schemaVersion.isBlank()
                || schemaVersion.trim().length() > 32) {
            throw new IllegalArgumentException(
                    "Assessment schema version must contain 1 to 32 characters.");
        }

        if (assessmentPayload == null || !assessmentPayload.isObject()) {
            throw new IllegalArgumentException(
                    "Assessment payload must be a JSON object.");
        }

        if (generatedAt == null) {
            throw new IllegalArgumentException(
                    "Assessment generation timestamp must not be null.");
        }

        this.aiTask = aiTask;
        this.schemaVersion = schemaVersion.trim();
        this.assessmentPayload = assessmentPayload.deepCopy();
        this.generatedAt = generatedAt;
    }

    public UUID getId() {
        return id;
    }

    public AiTask getAiTask() {
        return aiTask;
    }

    public String getSchemaVersion() {
        return schemaVersion;
    }

    public JsonNode getAssessmentPayload() {
        return assessmentPayload == null
                ? null
                : assessmentPayload.deepCopy();
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}