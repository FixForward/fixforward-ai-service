package com.fixforward.ai.service;

import com.fixforward.ai.domain.entity.AiUsageLog;
import com.fixforward.ai.domain.enums.AiUsageOperation;
import com.fixforward.ai.domain.enums.AiUsageStatus;
import com.fixforward.ai.dto.AiUsageContext;
import com.fixforward.ai.repository.AiUsageLogRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AiUsageLoggingIntegrationTests {

    @Autowired
    private AiUsageLoggingService usageLoggingService;

    @Autowired
    private AiUsageLogRepository usageLogRepository;

    private final UUID correlationId = UUID.randomUUID();

    @AfterEach
    void cleanUpUsageLogs() {
        List<AiUsageLog> records =
                usageLogRepository.findByCorrelationIdOrderByCreatedAtAsc(
                        correlationId);

        usageLogRepository.deleteAll(records);
    }

    @Test
    void persistsSuccessfulAndFailedUsageRecordsInPostgres() {
        AiUsageContext successfulInvocation = new AiUsageContext(
                AiUsageOperation.INVOICE_EXTRACTION,
                correlationId,
                null,
                1);

        AiUsageContext failedInvocation = new AiUsageContext(
                AiUsageOperation.INVOICE_EXTRACTION,
                correlationId,
                null,
                2);

        usageLoggingService.record(
                successfulInvocation,
                "integration-test-model",
                31,
                12,
                43,
                125,
                AiUsageStatus.SUCCESS,
                null);

        usageLoggingService.record(
                failedInvocation,
                "integration-test-model",
                null,
                null,
                null,
                250,
                AiUsageStatus.FAILED,
                "AI_PROVIDER_ERROR");

        List<AiUsageLog> records =
                usageLogRepository.findByCorrelationIdOrderByCreatedAtAsc(
                        correlationId);

        assertEquals(2, records.size());

        AiUsageLog success = records.stream()
                .filter(record -> record.getStatus() == AiUsageStatus.SUCCESS)
                .findFirst()
                .orElseThrow();

        assertEquals(correlationId, success.getCorrelationId());
        assertNull(success.getAiTaskId());
        assertEquals(AiUsageOperation.INVOICE_EXTRACTION, success.getOperationType());
        assertEquals("groq", success.getProvider());
        assertEquals("integration-test-model", success.getModel());
        assertEquals(31, success.getPromptTokens());
        assertEquals(12, success.getCompletionTokens());
        assertEquals(43, success.getTotalTokens());
        assertEquals(125, success.getDurationMs());
        assertEquals(1, success.getAttemptNumber());
        assertNull(success.getErrorCode());
        assertNotNull(success.getCreatedAt());

        AiUsageLog failure = records.stream()
                .filter(record -> record.getStatus() == AiUsageStatus.FAILED)
                .findFirst()
                .orElseThrow();

        assertEquals(correlationId, failure.getCorrelationId());
        assertNull(failure.getAiTaskId());
        assertEquals(AiUsageOperation.INVOICE_EXTRACTION, failure.getOperationType());
        assertEquals("groq", failure.getProvider());
        assertEquals("integration-test-model", failure.getModel());
        assertNull(failure.getPromptTokens());
        assertNull(failure.getCompletionTokens());
        assertNull(failure.getTotalTokens());
        assertEquals(250, failure.getDurationMs());
        assertEquals(2, failure.getAttemptNumber());
        assertEquals("AI_PROVIDER_ERROR", failure.getErrorCode());
        assertNotNull(failure.getCreatedAt());
    }
}