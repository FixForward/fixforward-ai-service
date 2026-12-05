package com.fixforward.ai.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.service.AiEventOutboxClaimService.ClaimedOutboxEvent;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Publishes durable JSON assessment events using correlated publisher confirms.
 *
 * A publication is successful only when RabbitMQ acknowledges the message
 * and the mandatory message has not been returned as unroutable.
 */
@Component
public class RabbitAiAssessmentEventPublisher
        implements AiAssessmentEventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final String exchangeName;
    private final Duration confirmTimeout;

    public RabbitAiAssessmentEventPublisher(
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper,
            @Value("${fixforward.ai.outbox.exchange:fixforward.events}")
            String exchangeName,
            @Value("${fixforward.ai.outbox.publisher.confirm-timeout:5s}")
            Duration confirmTimeout) {

        if (exchangeName == null || exchangeName.isBlank()) {
            throw new IllegalArgumentException(
                    "Assessment event exchange name is required.");
        }

        if (confirmTimeout == null
                || confirmTimeout.isZero()
                || confirmTimeout.isNegative()) {
            throw new IllegalArgumentException(
                    "Publisher confirm timeout must be positive.");
        }

        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.exchangeName = exchangeName;
        this.confirmTimeout = confirmTimeout;
    }

    @Override
    public void publish(ClaimedOutboxEvent event) {
        if (event == null) {
            throw new IllegalArgumentException(
                    "Claimed outbox event is required.");
        }

        JsonNode envelope = readEnvelope(event.payloadJson());

        String payloadEventId = envelope.path("eventId").asText(null);
        String eventName = envelope.path("eventName").asText(null);
        String correlationId = envelope.path("correlationId").asText(null);
        String producer = envelope.path("producer").asText(null);
        int schemaVersion = envelope.path("schemaVersion").asInt(-1);

        if (!event.eventId().toString().equals(payloadEventId)
                || eventName == null
                || eventName.isBlank()
                || correlationId == null
                || producer == null
                || producer.isBlank()
                || schemaVersion < 1) {
            throw new AiEventPublicationException(
                    "INVALID_EVENT_ENVELOPE",
                    "Persisted assessment event envelope is invalid.");
        }

        try {
            UUID.fromString(correlationId);
        } catch (IllegalArgumentException exception) {
            throw new AiEventPublicationException(
                    "INVALID_EVENT_ENVELOPE",
                    "Persisted assessment event correlation ID is invalid.");
        }

        MessageProperties properties = new MessageProperties();

        properties.setContentType("application/json");
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        properties.setMessageId(event.eventId().toString());
        properties.setCorrelationId(correlationId);
        properties.setType(eventName);
        properties.setHeader("schemaVersion", schemaVersion);
        properties.setHeader("producer", producer);

        Message message = new Message(
                event.payloadJson().getBytes(StandardCharsets.UTF_8),
                properties);

        CorrelationData correlationData =
                new CorrelationData(event.eventId().toString());

        try {
            rabbitTemplate.send(
                    exchangeName,
                    event.routingKey(),
                    message,
                    correlationData);

            CorrelationData.Confirm confirm =
                    correlationData.getFuture().get(
                            Math.max(1, confirmTimeout.toMillis()),
                            TimeUnit.MILLISECONDS);

            if (!confirm.ack()) {
                throw new AiEventPublicationException(
                        "BROKER_NACK",
                        "RabbitMQ negatively acknowledged the assessment event.");
            }

            ReturnedMessage returnedMessage = correlationData.getReturned();

            if (returnedMessage != null) {
                throw new AiEventPublicationException(
                        "MESSAGE_RETURNED",
                        "RabbitMQ returned the assessment event as unroutable.");
            }

        } catch (AiEventPublicationException exception) {
            throw exception;

        } catch (TimeoutException exception) {
            throw new AiEventPublicationException(
                    "CONFIRM_TIMEOUT",
                    "RabbitMQ publisher confirmation timed out.",
                    exception);

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            throw new AiEventPublicationException(
                    "PUBLISH_INTERRUPTED",
                    "RabbitMQ publisher confirmation was interrupted.",
                    exception);

        } catch (ExecutionException exception) {
            throw new AiEventPublicationException(
                    "CONFIRM_FAILED",
                    "RabbitMQ publisher confirmation could not be obtained.",
                    exception);

        } catch (RuntimeException exception) {
            throw new AiEventPublicationException(
                    "SEND_FAILED",
                    "RabbitMQ rejected or failed the publication operation.",
                    exception);
        }
    }

    private JsonNode readEnvelope(String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank()) {
            throw new AiEventPublicationException(
                    "INVALID_EVENT_PAYLOAD",
                    "Persisted assessment event payload is empty.");
        }

        try {
            JsonNode envelope = objectMapper.readTree(payloadJson);

            if (envelope == null || !envelope.isObject()) {
                throw new AiEventPublicationException(
                        "INVALID_EVENT_PAYLOAD",
                        "Persisted assessment event payload must be a JSON object.");
            }

            return envelope;

        } catch (JsonProcessingException exception) {
            throw new AiEventPublicationException(
                    "INVALID_EVENT_PAYLOAD",
                    "Persisted assessment event payload is not valid JSON.",
                    exception);
        }
    }
}