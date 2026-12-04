package com.fixforward.ai.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class AiEventOutboxConcurrencyIntegrationTests {

    @Autowired
    private AiEventOutboxRepository outboxRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void concurrentDispatchersSkipRowsLockedByAnotherTransaction() throws Exception {
        TransactionTemplate transactionTemplate =
                new TransactionTemplate(transactionManager);

        transactionTemplate.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        AiEventOutbox first = newEvent(Instant.now().minusSeconds(120));
        AiEventOutbox second = newEvent(Instant.now().minusSeconds(120));

        // Seed two due events and force deterministic database ordering.
        transactionTemplate.executeWithoutResult(status -> {
            outboxRepository.saveAndFlush(first);
            outboxRepository.saveAndFlush(second);

            jdbcTemplate.update(
                    """
                    UPDATE ai_event_outbox
                    SET created_at = ?
                    WHERE event_id = ?
                    """,
                    Timestamp.from(Instant.parse("2000-01-01T00:00:00Z")),
                    first.getEventId());

            jdbcTemplate.update(
                    """
                    UPDATE ai_event_outbox
                    SET created_at = ?
                    WHERE event_id = ?
                    """,
                    Timestamp.from(Instant.parse("2000-01-01T00:00:01Z")),
                    second.getEventId());
        });

        CountDownLatch firstTransactionHasLock = new CountDownLatch(1);
        CountDownLatch releaseFirstTransaction = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<UUID> firstFuture = null;
        Future<UUID> secondFuture = null;

        try {
            // Transaction A claims the first row and deliberately remains open.
            firstFuture = executor.submit(() ->
                    transactionTemplate.execute(status -> {
                        List<AiEventOutbox> selected =
                                outboxRepository.findDueForUpdateSkipLocked(
                                        Instant.now(),
                                        1);

                        if (selected.size() != 1) {
                            throw new AssertionError(
                                    "Transaction A expected to select exactly one row.");
                        }

                        UUID selectedEventId = selected.get(0).getEventId();

                        firstTransactionHasLock.countDown();

                        try {
                            if (!releaseFirstTransaction.await(
                                    15,
                                    TimeUnit.SECONDS)) {
                                throw new IllegalStateException(
                                        "Timed out waiting to release transaction A.");
                            }
                        } catch (InterruptedException exception) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(
                                    "Transaction A was interrupted.",
                                    exception);
                        }

                        return selectedEventId;
                    }));

            assertTrue(
                    firstTransactionHasLock.await(10, TimeUnit.SECONDS),
                    "Transaction A did not acquire its row lock in time.");

            // Transaction B must skip A's locked row and select the second row.
            secondFuture = executor.submit(() ->
                    transactionTemplate.execute(status -> {
                        List<AiEventOutbox> selected =
                                outboxRepository.findDueForUpdateSkipLocked(
                                        Instant.now(),
                                        1);

                        if (selected.size() != 1) {
                            throw new AssertionError(
                                    "Transaction B expected to select exactly one row.");
                        }

                        return selected.get(0).getEventId();
                    }));

            UUID secondSelectedId;

            try {
                secondSelectedId = secondFuture.get(5, TimeUnit.SECONDS);
            } catch (TimeoutException exception) {
                throw new AssertionError(
                        "Transaction B blocked instead of skipping transaction A's locked row.",
                        exception);
            }

            assertEquals(
                    second.getEventId(),
                    secondSelectedId,
                    "Transaction B should select the second event.");

            releaseFirstTransaction.countDown();

            UUID firstSelectedId = firstFuture.get(5, TimeUnit.SECONDS);

            assertEquals(
                    first.getEventId(),
                    firstSelectedId,
                    "Transaction A should retain the first event.");

            assertNotEquals(
                    firstSelectedId,
                    secondSelectedId,
                    "Concurrent dispatchers must not select the same locked row.");

        } finally {
            // Always release transaction A, including on assertion failures.
            releaseFirstTransaction.countDown();

            executor.shutdown();

            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();

                if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Concurrency-test worker threads did not terminate.");
                }
            }

            // Delete only the two rows created by this test.
            transactionTemplate.executeWithoutResult(status -> {
                outboxRepository.deleteAllById(
                        List.of(first.getId(), second.getId()));

                outboxRepository.flush();
            });
        }
    }

    private AiEventOutbox newEvent(Instant nextAttemptAt) {
        UUID eventId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        Instant occurredAt = Instant.now();

        ObjectNode data = objectMapper.createObjectNode();
        data.put("repairRequestId", correlationId.toString());

        ObjectNode envelope = objectMapper.createObjectNode();
        envelope.put("eventId", eventId.toString());
        envelope.put("eventName", "AIRepairAssessmentCompleted");
        envelope.put("schemaVersion", 1);
        envelope.put("occurredAt", occurredAt.toString());
        envelope.put("producer", "fixforward-ai-service");
        envelope.put("correlationId", correlationId.toString());
        envelope.set("data", data);

        return new AiEventOutbox(
                eventId,
                "AIRepairAssessmentCompleted",
                "ai.repair-assessment.completed.v1",
                1,
                "fixforward-ai-service",
                correlationId,
                occurredAt,
                envelope,
                nextAttemptAt);
    }
}