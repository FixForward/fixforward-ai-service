package com.fixforward.ai.service;

import com.fixforward.ai.service.AiEventOutboxClaimService.ClaimedOutboxEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

class AiEventOutboxDispatcherTests {

    private static final UUID OUTBOX_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static final UUID EVENT_ID =
            UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    private static final UUID LEASE_TOKEN =
            UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    private static final String ROUTING_KEY =
            "ai.repair-assessment.completed.v1";

    private AiEventOutboxClaimService claimService;
    private AiAssessmentEventPublisher eventPublisher;
    private AiEventOutboxPublicationService publicationService;
    private AiEventOutboxDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        claimService = mock(AiEventOutboxClaimService.class);
        eventPublisher = mock(AiAssessmentEventPublisher.class);
        publicationService = mock(AiEventOutboxPublicationService.class);

        dispatcher = new AiEventOutboxDispatcher(
                claimService,
                eventPublisher,
                publicationService);
    }

    @Test
    void publishesClaimedEventAndPersistsBrokerAcknowledgement() {
        ClaimedOutboxEvent event = claimedEvent();

        when(claimService.claimDueEvents())
                .thenReturn(List.of(event));

        dispatcher.dispatchDueEvents();

        verify(eventPublisher).publish(event);

        verify(publicationService).markPublished(
                OUTBOX_ID,
                LEASE_TOKEN);

        verify(publicationService, never()).scheduleRetry(
                any(),
                any(),
                anyString());
    }

    @Test
    void schedulesRetryWhenPublisherReturnsControlledFailure() {
        ClaimedOutboxEvent event = claimedEvent();

        when(claimService.claimDueEvents())
                .thenReturn(List.of(event));

        doThrow(new AiEventPublicationException(
                "BROKER_NACK",
                "Broker negatively acknowledged the event."))
                .when(eventPublisher)
                .publish(event);

        dispatcher.dispatchDueEvents();

        verify(publicationService).scheduleRetry(
                OUTBOX_ID,
                LEASE_TOKEN,
                "BROKER_NACK");

        verify(publicationService, never()).markPublished(
                any(),
                any());
    }

    @Test
    void usesSafeFallbackCodeForUnexpectedPublisherFailure() {
        ClaimedOutboxEvent event = claimedEvent();

        when(claimService.claimDueEvents())
                .thenReturn(List.of(event));

        doThrow(new IllegalStateException("Unexpected internal failure."))
                .when(eventPublisher)
                .publish(event);

        dispatcher.dispatchDueEvents();

        verify(publicationService).scheduleRetry(
                OUTBOX_ID,
                LEASE_TOKEN,
                "PUBLISH_FAILED");
    }

    @Test
    void doesNotScheduleAnotherRetryWhenOutboxAcknowledgementFails() {
        ClaimedOutboxEvent event = claimedEvent();

        when(claimService.claimDueEvents())
                .thenReturn(List.of(event));

        doThrow(new IllegalStateException("Database unavailable."))
                .when(publicationService)
                .markPublished(OUTBOX_ID, LEASE_TOKEN);

        assertDoesNotThrow(dispatcher::dispatchDueEvents);

        verify(eventPublisher).publish(event);

        verify(publicationService, never()).scheduleRetry(
                any(),
                any(),
                anyString());
    }

    @Test
    void doesNothingWhenNoDueEventsExist() {
        when(claimService.claimDueEvents())
                .thenReturn(List.of());

        dispatcher.dispatchDueEvents();

        verifyNoInteractions(eventPublisher);
        verifyNoInteractions(publicationService);
    }

    @Test
    void toleratesClaimFailureAndWaitsForNextScheduledPoll() {
        when(claimService.claimDueEvents())
                .thenThrow(new IllegalStateException("Database unavailable."));

        assertDoesNotThrow(dispatcher::dispatchDueEvents);

        verifyNoInteractions(eventPublisher);
        verifyNoInteractions(publicationService);
    }

    private static ClaimedOutboxEvent claimedEvent() {
        return new ClaimedOutboxEvent(
                OUTBOX_ID,
                EVENT_ID,
                LEASE_TOKEN,
                ROUTING_KEY,
                "{\"eventId\":\"" + EVENT_ID + "\"}",
                1);
    }
}