package com.fixforward.ai.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import com.fixforward.ai.dto.AiUsageContext;
import com.fixforward.ai.dto.PossibleCause;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.repository.AiEventOutboxRepository;
import com.fixforward.ai.repository.AiTaskRepository;
import com.fixforward.ai.repository.RepairAssessmentRepository;
import com.fixforward.ai.structured.StructuredOutputService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/**
 * Exercises the complete broker-to-assessment-to-outbox-to-broker path.
 *
 * PostgreSQL and RabbitMQ are real services supplied by the CI job.
 * Only the external model call is stubbed, so this test is deterministic
 * and does not require a live Groq/OpenAI credential.
 */
@SpringBootTest(properties = {
        "fixforward.ai.outbox.publisher.enabled=true",
        "fixforward.ai.outbox.exchange=fixforward.ai.e2e.events",
        "fixforward.ai.outbox.publisher.poll-interval=100ms",
        "fixforward.ai.outbox.publisher.confirm-timeout=5s",
        "fixforward.ai.consumer.listener-auto-startup=true"
})
class RepairRequestSubmittedRabbitMqEndToEndTests {

    private static final String INBOUND_EXCHANGE = "fixforward.events";
    private static final String INBOUND_ROUTING_KEY = "repair-request.submitted.v1";
    private static final String OUTBOUND_EXCHANGE = "fixforward.ai.e2e.events";
    private static final String OUTBOUND_ROUTING_KEY = "ai.repair-assessment.completed.v1";

    @Autowired
    private ConnectionFactory connectionFactory;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AiTaskRepository aiTaskRepository;

    @Autowired
    private RepairAssessmentRepository repairAssessmentRepository;

    @Autowired
    private AiEventOutboxRepository outboxRepository;

    @MockitoBean
    private StructuredOutputService structuredOutputService;

    private RabbitAdmin rabbitAdmin;
    private String completionQueue;
    private UUID repairRequestId;

    @BeforeEach
    void setUp() {
        rabbitAdmin = new RabbitAdmin(connectionFactory);
        completionQueue = "fixforward.ai.e2e.completed." + UUID.randomUUID();

        TopicExchange outboundExchange = new TopicExchange(OUTBOUND_EXCHANGE, true, false);
        Queue queue = new Queue(completionQueue, false, false, false);
        rabbitAdmin.declareExchange(outboundExchange);
        rabbitAdmin.declareQueue(queue);
        rabbitAdmin.declareBinding(
                BindingBuilder.bind(queue).to(outboundExchange).with(OUTBOUND_ROUTING_KEY));

        when(structuredOutputService.generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class),
                any(AiUsageContext.class)))
                .thenReturn(validAssessment());
    }

    @AfterEach
    void cleanUp() {
        if (completionQueue != null) {
            rabbitAdmin.deleteQueue(completionQueue);
        }
        if (repairRequestId == null) {
            return;
        }

        outboxRepository.deleteAll(outboxRepository.findByCorrelationId(repairRequestId));
        aiTaskRepository.findByRepairRequestIdAndTaskType(
                repairRequestId, AiTaskType.REPAIR_ASSESSMENT).ifPresent(task -> {
            repairAssessmentRepository.findByAiTask_Id(task.getId())
                    .ifPresent(repairAssessmentRepository::delete);
            aiTaskRepository.delete(task);
        });
    }

    @Test
    void consumesRepairRequestAndPublishesPersistedAssessmentThroughRabbitMq() throws Exception {
        repairRequestId = UUID.randomUUID();

        RepairRequestSubmittedEvent submitted = new RepairRequestSubmittedEvent(
                UUID.randomUUID(),
                RepairRequestSubmittedEvent.EVENT_TYPE,
                RepairRequestSubmittedEvent.SCHEMA_VERSION,
                Instant.now(),
                repairRequestId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "SUBMITTED",
                List.of(),
                new RepairRequestSubmittedEvent.FaultDetails(
                        UUID.randomUUID(),
                        "Washer stops during the wash cycle",
                        "E21",
                        "Humming sound before stopping"));

        MessageProperties properties = new MessageProperties();
        properties.setContentType("application/json");
        properties.setContentEncoding("UTF-8");
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        rabbitTemplate.send(
                INBOUND_EXCHANGE,
                INBOUND_ROUTING_KEY,
                new Message(objectMapper.writeValueAsBytes(submitted), properties));

        JsonNode completion = receiveCompletionFor(repairRequestId, 30_000L);

        assertNotNull(completion, "AIRepairAssessmentCompleted was not received from RabbitMQ.");
        assertEquals("AIRepairAssessmentCompleted", completion.path("eventName").asText());
        assertEquals(1, completion.path("schemaVersion").asInt());
        assertEquals(repairRequestId.toString(), completion.path("data")
                .path("repairRequestId").asText());
        assertEquals("2", completion.path("data")
                .path("assessmentSchemaVersion").asText());
        assertEquals("APPLIANCE_DIAGNOSTICS", completion.path("data")
                .path("assessment").path("faultCategory").asText());
        assertFalse(completion.path("eventId").asText().isBlank());

        AiTask task = aiTaskRepository.findByRepairRequestIdAndTaskType(
                        repairRequestId, AiTaskType.REPAIR_ASSESSMENT)
                .orElseThrow(() -> new AssertionError("AI task was not persisted."));
        assertEquals(AiTaskStatus.COMPLETED, task.getStatus());
        assertEquals(1, task.getAttemptCount());

        var assessment = repairAssessmentRepository.findByAiTask_Id(task.getId())
                .orElseThrow(() -> new AssertionError("Repair assessment was not persisted."));
        assertEquals("2", assessment.getSchemaVersion());
        assertEquals("APPLIANCE_DIAGNOSTICS",
                assessment.getAssessmentPayload().path("faultCategory").asText());

        List<AiEventOutbox> events = outboxRepository.findByCorrelationId(repairRequestId);
        assertEquals(1, events.size(), "Exactly one completion event must be stored in the outbox.");
    }

    private JsonNode receiveCompletionFor(UUID expectedRepairRequestId, long timeoutMillis)
            throws Exception {
        long deadline = System.nanoTime() + timeoutMillis * 1_000_000L;
        while (System.nanoTime() < deadline) {
            Message message = rabbitTemplate.receive(completionQueue, 500L);
            if (message == null) {
                continue;
            }

            JsonNode event = objectMapper.readTree(message.getBody());
            String actualRepairRequestId = event.path("data")
                    .path("repairRequestId").asText();
            if (expectedRepairRequestId.toString().equals(actualRepairRequestId)) {
                return event;
            }
        }
        return null;
    }

    private RepairAssessmentFields validAssessment() {
        return new RepairAssessmentFields(
                "Washer stops during the wash cycle.",
                List.of(new PossibleCause(
                        "Possible drainage obstruction",
                        "The reported stopping behaviour may be consistent with a drainage issue.",
                        new BigDecimal("0.65"))),
                "MODERATE",
                List.of("Stop the cycle and consult the user-accessible filter instructions."),
                List.of("The displayed error code has not been independently verified."),
                List.of("Does the washer display an error code?"),
                List.of("Arrange qualified inspection if the issue continues."),
                List.of("Do not open the appliance or work on internal electrical components."),
                new BigDecimal("0.70"),
                "Possible causes are advisory and are not confirmed diagnoses.",
                "APPLIANCE_DIAGNOSTICS",
                List.of("appliance diagnostics"));
    }
}
