# R4 broker-to-assessment end-to-end verification

The test `RepairRequestSubmittedRabbitMqEndToEndTests` exercises the complete
R4 mandatory-assessment message path against real PostgreSQL and RabbitMQ
services:

1. Publish a version-1 `RepairRequestSubmitted` JSON event to
   `fixforward.events` using `repair-request.submitted.v1`.
2. Let the running Spring AMQP listener validate and consume the event.
3. Generate a deterministic assessment through a stubbed
   `StructuredOutputService`; this avoids a live model credential and keeps
   the test repeatable.
4. Verify the AI task and schema-v2 assessment are committed to PostgreSQL.
5. Verify the transactional outbox dispatcher publishes
   `AIRepairAssessmentCompleted` to RabbitMQ and that the event can be
   received from a queue bound to the completion routing key.
6. Verify exactly one completion event is stored for the repair request.

The test deliberately does **not** claim to verify Groq/OpenAI network
availability or model quality. Live provider evaluation remains a separate
credentialed acceptance activity. The GitHub Actions job provisions isolated
PostgreSQL and RabbitMQ containers before running `mvn clean verify`, then
builds the Java 21 Docker image.

Required CI environment is already supplied by
`.github/workflows/ai-service-ci.yml`: `DB_URL`, `DB_USERNAME`,
`DB_PASSWORD`, `RABBITMQ_HOST`, `RABBITMQ_PORT`,
`RABBITMQ_DEFAULT_USER`, and `RABBITMQ_DEFAULT_PASS`.
