package com.fixforward.ai.service;



import com.fasterxml.jackson.databind.ObjectMapper;

import com.fasterxml.jackson.databind.node.ObjectNode;

import com.fixforward.ai.domain.entity.AiEventOutbox;

import com.fixforward.ai.domain.enums.AiEventOutboxStatus;

import com.fixforward.ai.repository.AiEventOutboxRepository;

import org.junit.jupiter.api.AfterEach;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.boot.test.context.SpringBootTest;



import java.time.Instant;

import java.util.ArrayList;

import java.util.List;

import java.util.UUID;



import static org.junit.jupiter.api.Assertions.*;



@SpringBootTest

class AiEventOutboxPublicationServiceIntegrationTests {



    @Autowired

    private AiEventOutboxRepository repository;



    @Autowired

    private AiEventOutboxPublicationService publicationService;



    private final List<UUID> createdEventIds = new ArrayList<>();



    @AfterEach

    void cleanUp() {

        for (UUID eventId : createdEventIds) {

            repository.findByEventId(eventId)

                    .ifPresent(repository::delete);

        }

    }



    @Test

    void persistsPublishedStateAndClearsPublicationLease() {

        AiEventOutbox event = createClaimedEvent();

        UUID leaseToken = event.getLeaseToken();



        publicationService.markPublished(event.getId(), leaseToken);



        AiEventOutbox persisted = repository.findByEventId(event.getEventId())

                .orElseThrow();



        assertEquals(AiEventOutboxStatus.PUBLISHED, persisted.getStatus());

        assertNotNull(persisted.getPublishedAt());

        assertNull(persisted.getLockedUntil());

        assertNull(persisted.getLeaseToken());

        assertNull(persisted.getLastErrorCode());

    }



    @Test

    void persistsRetryStateAndCappedBackoffTimestamp() {

        AiEventOutbox event = createClaimedEvent();

        UUID leaseToken = event.getLeaseToken();

        Instant beforeRetry = Instant.now();



        publicationService.scheduleRetry(

                event.getId(),

                leaseToken,

                "broker_unavailable");



        Instant afterRetry = Instant.now();



        AiEventOutbox persisted = repository.findByEventId(event.getEventId())

                .orElseThrow();



        assertEquals(AiEventOutboxStatus.PENDING, persisted.getStatus());

        assertEquals(1, persisted.getPublishAttempts());

        assertTrue(persisted.getNextAttemptAt().isAfter(beforeRetry));

        assertTrue(

                !persisted.getNextAttemptAt().isAfter(afterRetry.plusSeconds(15)));



        assertEquals("BROKER_UNAVAILABLE", persisted.getLastErrorCode());

        assertNull(persisted.getLockedUntil());

        assertNull(persisted.getLeaseToken());

    }



    @Test

    void staleLeaseCannotChangeReclaimedDatabaseRecord() {

        AiEventOutbox event = newNewEvent();



        Instant firstClaimAt = Instant.now();



        event.markPublishing(

                firstClaimAt,

                firstClaimAt.plusSeconds(30));



        UUID staleToken = event.getLeaseToken();



        Instant secondClaimAt = firstClaimAt.plusSeconds(31);



        event.markPublishing(

                secondClaimAt,

                secondClaimAt.plusSeconds(120));



        UUID currentToken = event.getLeaseToken();



        repository.saveAndFlush(event);



        assertNotEquals(staleToken, currentToken);



        assertThrows(

                IllegalStateException.class,

                () -> publicationService.markPublished(

                        event.getId(),

                        staleToken));



        AiEventOutbox persisted = repository.findByEventId(event.getEventId())

                .orElseThrow();



        assertEquals(AiEventOutboxStatus.PUBLISHING, persisted.getStatus());

        assertEquals(currentToken, persisted.getLeaseToken());

        assertEquals(2, persisted.getPublishAttempts());

        assertNull(persisted.getPublishedAt());

    }



    private AiEventOutbox createClaimedEvent() {

        AiEventOutbox event = newNewEvent();



        Instant now = Instant.now();



        event.markPublishing(now, now.plusSeconds(60));



        repository.saveAndFlush(event);



        return event;

    }



    private AiEventOutbox newNewEvent() {

        UUID eventId = UUID.randomUUID();

        UUID correlationId = UUID.randomUUID();

        Instant occurredAt = Instant.now();



        ObjectMapper mapper = new ObjectMapper();



        ObjectNode data = mapper.createObjectNode()

                .put("repairRequestId", correlationId.toString());



        ObjectNode envelope = mapper.createObjectNode()

                .put("eventId", eventId.toString())

                .put("eventName", "AIRepairAssessmentCompleted")

                .put("schemaVersion", 1)

                .put("occurredAt", occurredAt.toString())

                .put("producer", "fixforward-ai-service")

                .put("correlationId", correlationId.toString())

                .set("data", data);



        AiEventOutbox event = new AiEventOutbox(

                eventId,

                "AIRepairAssessmentCompleted",

                "ai.repair-assessment.completed.v1",

                1,

                "fixforward-ai-service",

                correlationId,

                occurredAt,

                envelope,

                occurredAt.minusSeconds(5));



        createdEventIds.add(eventId);



        return event;

    }

}