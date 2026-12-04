package com.fixforward.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.service.AiEventOutboxClaimService.ClaimedOutboxEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RabbitAiAssessmentEventPublisherTests {

    private static final String EXCHANGE = "fixforward.events";
    private static final String ROUTING_KEY =
            "ai.repair-assessment.completed.v1";

    private static final UUID OUTBOX_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static final UUID EVENT_ID =
            UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    private static final UUID LEASE_TOKEN =
            UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    private static final UUID CORRELATION_ID =
            UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    private static final String PAYLOAD = """
            {
              "eventId": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",
              "eventName": "AIRepairAssessmentCompleted",
              "schemaVersion": 1,
              "occurredAt": "2026-12-04T13:00:00Z",
              "producer": "fixforward-ai-service",
              "correlationId": "dddddddd-dddd-dddd-dddd-dddddddddddd",
              "data": {
                "repairRequestId": "dddddddd-dddd-dddd-dddd-dddddddddddd"
              }
            }
            """;

    private RabbitTemplate rabbitTemplate;
    private RabbitAiAssessmentEventPublisher publisher;

    @BeforeEach
    void setUp() {
        rabbitTemplate = mock(RabbitTemplate.class);

        publisher = new RabbitAiAssessmentEventPublisher(
                rabbitTemplate,
                new ObjectMapper(),
                EXCHANGE,
                Duration.ofSeconds(1));
    }

    @Test
    void publishesPersistentJsonMessageWithEventMetadata() {
        completeConfirm(true, false);

        publisher.publish(claimedEvent());

        var messageCaptor = org.mockito.ArgumentCaptor.forClass(Message.class);
        var correlationCaptor =
                org.mockito.ArgumentCaptor.forClass(CorrelationData.class);

        verify(rabbitTemplate).send(
                eq(EXCHANGE),
                eq(ROUTING_KEY),
                messageCaptor.capture(),
                correlationCaptor.capture());

        Message message = messageCaptor.getValue();

        assertEquals(
                "application/json",
                message.getMessageProperties().getContentType());

        assertEquals(
                "UTF-8",
                message.getMessageProperties().getContentEncoding());

        assertEquals(
                MessageDeliveryMode.PERSISTENT,
                message.getMessageProperties().getDeliveryMode());

        assertEquals(
                EVENT_ID.toString(),
                message.getMessageProperties().getMessageId());

        assertEquals(
                CORRELATION_ID.toString(),
                message.getMessageProperties().getCorrelationId());

        assertEquals(
                "AIRepairAssessmentCompleted",
                message.getMessageProperties().getType());

        assertEquals(
                1,
                message.getMessageProperties().getHeaders().get("schemaVersion"));

        assertEquals(
                "fixforward-ai-service",
                message.getMessageProperties().getHeaders().get("producer"));

        assertEquals(
                PAYLOAD,
                new String(message.getBody(), StandardCharsets.UTF_8));

        assertEquals(
                EVENT_ID.toString(),
                correlationCaptor.getValue().getId());
    }

    @Test
    void rejectsNegativePublisherConfirm() {
        completeConfirm(false, false);

        AiEventPublicationException exception = assertThrows(
                AiEventPublicationException.class,
                () -> publisher.publish(claimedEvent()));

        assertEquals("BROKER_NACK", exception.getErrorCode());
    }

    @Test
    void rejectsMandatoryReturnedMessageEvenWhenBrokerConfirms() {
        completeConfirm(true, true);

        AiEventPublicationException exception = assertThrows(
                AiEventPublicationException.class,
                () -> publisher.publish(claimedEvent()));

        assertEquals("MESSAGE_RETURNED", exception.getErrorCode());
    }

    @Test
    void rejectsPublisherConfirmTimeout() {
        RabbitAiAssessmentEventPublisher shortTimeoutPublisher =
                new RabbitAiAssessmentEventPublisher(
                        rabbitTemplate,
                        new ObjectMapper(),
                        EXCHANGE,
                        Duration.ofMillis(10));

        AiEventPublicationException exception = assertThrows(
                AiEventPublicationException.class,
                () -> shortTimeoutPublisher.publish(claimedEvent()));

        assertEquals("CONFIRM_TIMEOUT", exception.getErrorCode());
    }

    @Test
    void rejectsEnvelopeWhoseEventIdDoesNotMatchOutboxClaim() {
        String invalidPayload = PAYLOAD.replace(
                EVENT_ID.toString(),
                "eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");

        ClaimedOutboxEvent invalidEvent = new ClaimedOutboxEvent(
                OUTBOX_ID,
                EVENT_ID,
                LEASE_TOKEN,
                ROUTING_KEY,
                invalidPayload,
                1);

        AiEventPublicationException exception = assertThrows(
                AiEventPublicationException.class,
                () -> publisher.publish(invalidEvent));

        assertEquals(
                "INVALID_EVENT_ENVELOPE",
                exception.getErrorCode());

        verifyNoInteractions(rabbitTemplate);
    }

    private void completeConfirm(
            boolean acknowledged,
            boolean returned) {

        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);

            if (returned) {
                correlationData.setReturned(mock(ReturnedMessage.class));
            }

            correlationData.getFuture().complete(
                    new CorrelationData.Confirm(
                            acknowledged,
                            acknowledged ? null : "broker rejected message"));

            return null;

        }).when(rabbitTemplate).send(
                eq(EXCHANGE),
                eq(ROUTING_KEY),
                any(Message.class),
                any(CorrelationData.class));
    }

    private static ClaimedOutboxEvent claimedEvent() {
        return new ClaimedOutboxEvent(
                OUTBOX_ID,
                EVENT_ID,
                LEASE_TOKEN,
                ROUTING_KEY,
                PAYLOAD,
                1);
    }
}