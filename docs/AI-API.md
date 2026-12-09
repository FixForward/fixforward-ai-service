# FixForward AI Service API and Integration Guide

## 1. Purpose and implementation status

The AI Service owns AI prompts, model orchestration, structured response
validation, AI task lifecycle, repair assessment persistence,
conversation/message persistence, and AI model usage metadata.

The internal document-extraction API is implemented. Its joint J2.4/J2.9
integration contract remains partially approved.

- Kashyap approved the core REST request/response contract and OAuth2 approach.
- Raja's joint integration approval remains pending.
- The current static service-token filter is a prototype/local-development
  mechanism, not production OAuth2 security.
- Production integration requires the agreed OAuth2 resource-server configuration.

## 2. Runtime overview

| Item | Current configuration |
|---|---|
| Application | ai-service |
| Java | 21 |
| Spring Boot | 4.2.0 |
| Spring AI BOM | 2.1.0 |
| Default HTTP port | 8084 |
| Database | PostgreSQL |
| Database name | fixforward_ai_db |
| Schema management | Flyway |
| Hibernate DDL mode | validate |
| Model provider | Groq |
| Default model | openai/gpt-oss-120b |
| Model API base URL | https://api.groq.com/openai/v1 |

The service imports `.env` as an optional local properties file.
Deployment environments should inject configuration through approved
environment and secret-management mechanisms.

## 3. Health endpoint

### GET /actuator/health

Returns the Spring Boot Actuator health status.

The application exposes the health and info Actuator endpoints,
hides health component details, and enables health probes.

Example healthy response:

```json
{
  "status": "UP"
}
```

## 4. Document extraction API

### POST /api/v1/document-extractions

Content type: application/json

The endpoint accepts OCR text from the Document Service and requests
structured extraction by the AI Service.

Request fields:

- `documentId`: UUID identifying the document.
- `documentType`: `INVOICE` or `WARRANTY`.
- `extractedText`: nonblank OCR text.

The request is validated before orchestration.

The response contains:

- `documentId`
- `documentType`
- `schemaVersion`
- Structured extracted fields.

The extraction schema covers applicable invoice and warranty information,
including brand, category, model and serial numbers, purchase date and price,
currency, warranty duration, warranty dates, coverage, and exclusions.

Each extracted field carries its value, confidence, and supporting evidence.

Missing or ambiguous information should remain null rather than being invented.
Evidence must be grounded in the supplied OCR text. Extracted information is
advisory and requires customer confirmation before becoming confirmed data.

### Current authentication

The endpoint currently uses the `X-Service-Token` header.

The expected server-side value is configured through:

`AI_SERVICE_SHARED_TOKEN`

Current behavior:

- Missing or incorrect request token: HTTP 401.
- Missing server-side token configuration: HTTP 503.

This is a prototype service-token mechanism, not production OAuth2 security.
The agreed production integration requires OAuth2 resource-server
authentication. Issuer, client, audience, scope, token lifetime, and
JWKS details must be finalized through joint integration work.

### Error responses

The current exception handler uses Spring ProblemDetail.

| Condition | HTTP status | Error code |
|---|---:|---|
| AI provider failure | 502 | AI_PROVIDER_FAILURE |
| Invalid structured AI response | 502 | AI_EXTRACTION_INVALID |
| Missing or invalid service token | 401 | Filter-level rejection |
| Server token not configured | 503 | Filter-level rejection |

The common cross-service error envelope under J2.8 remains pending
joint finalization. The current ProblemDetail responses are not
the final shared error contract.

## 5. Service ownership boundaries

The Document Service owns document storage, OCR, customer ownership,
and persistence of customer-confirmed facts.

The AI Service owns prompt execution, model orchestration,
structured response validation, and AI task processing.

The AI Service must not access the Document Service database or storage.
The Document Service supplies OCR text through the agreed API contract.

AI-extracted information is not automatically treated as customer-confirmed data.

## 6. Repair assessment contract v2

The persisted repair assessment DTO now uses `assessmentSchemaVersion: "2"`. In addition to the customer-facing advisory fields, it contains:

- `faultCategory`: one of `APPLIANCE_DIAGNOSTICS`, `ELECTRICAL`, `PLUMBING`, `REFRIGERATION`, `HVAC`, `MECHANICAL`, `ELECTRONICS`, `GAS_APPLIANCE`, `OTHER`, or `UNKNOWN`.
- `requiredSkills`: one to eight concise provider-matchable skill labels. These labels must use the skill names registered by providers for technicians; they are matching keys, not prose.

The RabbitMQ envelope and routing key remain v1; `assessmentSchemaVersion` independently versions the embedded assessment. Repair Request Service rejects unsupported assessment schema versions before publishing matching readiness. Older schema-v1 assessments do not contain matching fields and must not be treated as matching-ready.

## 7. Repair assessment events

The AI Service publishes assessment lifecycle events through
the transactional outbox.

Exchange:

`fixforward.events`

Exchange type: durable topic.

### Completion event

Event name:

`AIRepairAssessmentCompleted`

Routing key:

`ai.repair-assessment.completed.v1`

Event data:

- `repairRequestId`
- `aiTaskId`
- `assessmentId`
- `assessmentSchemaVersion`
- `assessment`

### Failure event

Event name:

`AIRepairAssessmentFailed`

Routing key:

`ai.repair-assessment.failed.v1`

Event data:

- `repairRequestId`
- `aiTaskId`
- `failureCode`
- `failureStage`
- `attemptCount`
- `maxAttempts`
- `terminal`
- `retryExhaustedAt`

### Common event envelope

- `eventId`
- `eventName`
- `schemaVersion`
- `occurredAt`
- `producer`
- `correlationId`
- `data`

### RabbitMQ topology

Repair-request-service queue:

`fixforward.repair-request-service.ai-assessment`

Dead-letter exchange:

`fixforward.events.dlx`

Dead-letter queue:

`fixforward.repair-request-service.ai-assessment.dlq`

Dead-letter routing key:

`repair-request-service.ai-assessment.dead`

The publisher uses persistent messages, publisher confirms,
and mandatory routing.

The outbox dispatcher is controlled by:

`AI_EVENT_OUTBOX_PUBLISHER_ENABLED`

It is disabled by default in local configuration.

Delivery is at-least-once. Consumers must be idempotent because
a message can be delivered again after an acknowledgement or lease failure.

### Inbound repair request submission consumer

The AI Service also consumes the producer's flat `RepairRequestSubmitted`
v1 event to start mandatory assessment processing.

- Exchange: `fixforward.events` (durable topic)
- Routing key: `repair-request.submitted.v1`
- AI Service queue: `fixforward.ai-service.repair-request-submitted`
- Dead-letter exchange: `fixforward.events.dlx`
- AI Service dead-letter queue: `fixforward.ai-service.repair-request-submitted.dlq`
- Dead-letter routing key: `ai-service.repair-request-submitted.dead`

The inbound producer payload uses `eventType`, `schemaVersion`,
`eventId`, `occurredAt`, `repairRequestId`, `customerId`,
`productId`, `status`, `attachmentDocumentIds`, and `faultDetails`.
This is intentionally distinct from the AI Service's outbound event envelope,
which uses `eventName` and nested `data`.

The listener validates the event and maps the fault description, error code,
and additional information into the existing assessment request. The current
producer contract does not supply product category, brand/model, symptom
lists, or troubleshooting history; the consumer does not infer those values.

The listener invokes the existing idempotent assessment orchestration.
Successful completion is acknowledged by the broker. Processing exceptions
are retried with bounded exponential backoff (three total broker deliveries
by default, with 30-second initial delay and a 5-minute cap); exhausted
messages are rejected without requeue and routed to the configured DLQ.
The persisted assessment retry policy also defaults to three total model
attempts with 30-second initial delay and a 5-minute cap. Keep the two
policies aligned when changing configuration.

This inbound event consumer does not create a public repair-assessment
REST endpoint. The outbound assessment event publisher and inbound
repair-request consumer are separate messaging responsibilities.

## 8. AI usage logging

AI usage metadata is persisted in the `ai_usage_logs` table.

Flyway migration:

`V6__create_ai_usage_logs.sql`

The table records metadata including:

- AI task reference, where applicable
- Correlation ID
- Operation type
- Provider and model
- Prompt, completion, and total token counts, when supplied
- Duration
- Attempt number
- Success or failure status
- Error code
- Creation timestamp

Supported operation types:

- `REPAIR_ASSESSMENT`
- `INVOICE_EXTRACTION`
- `WARRANTY_EXTRACTION`
- `QUOTATION_ANALYSIS`

Supported statuses:

- `SUCCESS`
- `FAILED`

Usage logging runs independently so that a logging failure does not
mask the model operation's result.

Prompts, OCR text, extracted document content, and credentials
are not intended to be stored in usage logs.

Attempt tracking represents application-level model invocations.
It does not independently record every internal HTTP retry
performed inside the model client.

## 9. Database migrations

Flyway manages the AI Service schema.

The current migration sequence is V1 through V7.
V6 creates AI usage logging; V7 extends the allowed operation types with `QUOTATION_ANALYSIS`.

Hibernate uses `ddl-auto=validate`; schema evolution is handled
through Flyway migrations.

## 10. Docker configuration

The repository contains a multi-stage Dockerfile.

The build stage uses Eclipse Temurin JDK 21.
The runtime stage uses Eclipse Temurin JRE 21.

The container:

- Runs as non-root user `10001:10001`.
- Exposes port 8084.
- Uses `/app/app.jar` as the application artifact.
- Excludes local environment files and build output through `.dockerignore`.

The `.env` file must not be copied into the Docker image.

## 11. GitHub Actions CI

The existing workflow is:

`.github/workflows/ai-service-ci.yml`

The workflow performs Maven verification using Java 21
and a PostgreSQL service container.

It supplies an empty Groq API key for tests, so tests do not
require a live Groq API call.

The workflow also builds the Docker image locally in the CI job.
It does not publish the image to a container registry.

Local Docker build and smoke testing have been performed.
Remote GitHub Actions execution is not claimed by this documentation.

## 12. Local development

Use `.env.example` as the local configuration reference.

The local `.env` file contains environment-specific values and secrets.
It must remain excluded from Git.

The local application health endpoint is:

`http://localhost:8084/actuator/health`

Run Maven verification from the project root:

```powershell
mvn --batch-mode --no-transfer-progress clean verify
```

Build the Docker image:

```powershell
docker build --tag fixforward-ai-service:local .
```

## 13. Outstanding integration decisions

The following joint integration items must not be treated as finalized:

- J2.8 common error envelope.
- OAuth2 issuer, client, audience, scope, token lifetime, and JWKS configuration.
- Final OCR text size limits.
- Timeout, retry, and idempotency agreement.
- Correlation/request ID propagation.
- Raja's joint approval of the document-extraction contract.

This document records the current AI Service implementation.
It does not replace the jointly approved cross-service contracts.

## 14. Quotation analysis API

The Quotation Service integration is documented in [QUOTATION-ANALYSIS.md](QUOTATION-ANALYSIS.md).

### POST /api/v1/quotation-analyses

Accepts a quotation ID, repair request ID, currency, deterministic totals, and itemised parts/labour. It returns an advisory structured analysis containing a summary, price assessment, value assessment, concrete risks, provider questions, recommendation, and disclaimer. It does not mutate the quotation or make an acceptance decision.

The endpoint is protected by the same development-only X-Service-Token filter as document extraction. This is not production OAuth2. Quotation Service must authorize the customer/quotation before calling AI Service and must not forward customer JWTs.

The operation is logged as QUOTATION_ANALYSIS; V7 extends the usage-log operation constraint. No prompt or quotation content is persisted in usage logs.

## 15. Lifecycle explanation API

### POST /api/v1/lifecycle-explanations

Accepts a deterministic lifecycle assessment and its already-ranked options. It returns an advisory summary, recommendation, and disclaimer; it does not calculate option values or change the submitted ranking.

The endpoint requires an Identity Service OAuth2 access token with the `lifecycle.explanation.write` scope and the configured internal-service audience. Lifecycle Service obtains this token using its dedicated client-credentials registration; customer access tokens are not forwarded to AI Service.

The operation is recorded as `LIFECYCLE_EXPLANATION`. Usage logs contain operation metadata only, not the prompt or lifecycle data. The endpoint and OAuth2 scope are implemented, but deployment still requires the Identity Service client and matching issuer, audience, JWKS, and service URLs to be configured.
