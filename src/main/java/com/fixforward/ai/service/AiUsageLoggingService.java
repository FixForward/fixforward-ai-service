package com.fixforward.ai.service;

import com.fixforward.ai.domain.entity.AiUsageLog;
import com.fixforward.ai.domain.enums.AiUsageStatus;
import com.fixforward.ai.dto.AiUsageContext;
import com.fixforward.ai.repository.AiUsageLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiUsageLoggingService {

    private static final String PROVIDER = "groq";

    private final AiUsageLogRepository usageLogRepository;

    public AiUsageLoggingService(
            AiUsageLogRepository usageLogRepository) {
        this.usageLogRepository = usageLogRepository;
    }

    /**
     * Persists one application-level model invocation independently of
     * the assessment or document-extraction business transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            AiUsageContext context,
            String model,
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens,
            long durationMs,
            AiUsageStatus status,
            String errorCode) {

        if (context == null) {
            throw new IllegalArgumentException(
                    "AI usage context must not be null.");
        }

        AiUsageLog usageLog = new AiUsageLog(
                context.aiTaskId(),
                context.correlationId(),
                context.operation(),
                PROVIDER,
                model,
                promptTokens,
                completionTokens,
                totalTokens,
                durationMs,
                context.attemptNumber(),
                status,
                errorCode);

        usageLogRepository.saveAndFlush(usageLog);
    }
}