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


## 15. R5.1-R5.5 — Technical knowledge RAG API

The first R5 increment provides a technical-knowledge-only RAG pipeline.

### Embedding and storage configuration

- Chat completions continue to use the Groq OpenAI-compatible endpoint.
- Embeddings use OpenAI `text-embedding-3-small`, configured independently through `OPENAI_API_KEY`.
- Embedding dimensions are fixed at 1536 to match Flyway V8 and the pgvector column. Changing the embedding model/dimension requires a full re-index and a coordinated database migration.
- PostgreSQL must provide the `vector`, `hstore` and `uuid-ossp` extensions. CI uses the `pgvector/pgvector:pg17` image.
- Flyway owns the `vector_store` and `ai_knowledge_documents` schema; Spring AI schema initialization remains disabled.

### POST /api/v1/knowledge-documents

Indexes one approved, non-customer technical document.

Request fields:

- `documentId`: stable UUID used for idempotent re-indexing.
- `title`: source title (maximum 200 characters).
- `sourceType`: `TECHNICAL_MANUAL`, `TROUBLESHOOTING_GUIDE` or `SAFETY_BULLETIN`.
- `sourceReference`: stable source-system reference, not a public URL requirement.
- `content`: extracted text, maximum 100,000 characters.

The service normalizes whitespace, splits text into 300-word chunks with 40-word overlap, computes embeddings, and upserts stable chunk IDs. If a document is shortened, obsolete trailing chunk IDs are deleted. The document index stores a SHA-256 content hash, source metadata and chunk count; raw content is held in the vector store because retrieval requires it.

All indexed chunks are tagged `visibility=PUBLIC_TECHNICAL`. This API intentionally does not accept customer IDs, product IDs, invoice text or private Product Passport records.

### POST /api/v1/knowledge-assistant/ask

Request:

```json
{
  "query": "What safety checks should be completed before troubleshooting?",
  "topK": 5
}
```

- `query`: nonblank question, maximum 2,000 characters.
- `topK`: 1 through 8 retrieved chunks.
- Similarity threshold: 0.55.
- Retrieval is restricted to `visibility=PUBLIC_TECHNICAL`.
- The model receives only retrieved excerpts and is instructed to treat the question and excerpts as untrusted data, avoid unsupported claims and cite source titles.
- If no sufficiently similar approved source is found, the service returns a non-grounded response without calling the chat model.

Response fields:

- `answer`: grounded answer or explicit insufficient-evidence response.
- `sources`: unique source-document citations (document ID, title, source type and source reference).
- `grounded`: whether a model answer was generated with approved retrieved context.

### Authentication and ownership boundary

Both endpoints currently use the prototype `X-Service-Token` filter. This is not production OAuth2, tenant isolation or customer authorization. They are internal-only during this increment. The shared technical corpus is not a substitute for Product Passport access control. R5.8-R5.9 must call owning business services using a verified caller identity and ownership authorization; the model must never authorize access or choose an arbitrary customer/product identifier.

### Verification boundary

Unit tests mock `EmbeddingModel`, `VectorStore` and `ChatClient`; they do not make paid provider calls. Flyway integration verification requires a real pgvector-enabled PostgreSQL instance. CI builds the Docker image but does not publish or deploy it.


## 16. R5.6 — AI-assisted fault diagnosis

### POST /api/v1/fault-diagnoses

Internal-only endpoint protected by `X-Service-Token`.

Request fields: `repairRequestId`, `productCategory`, optional `productBrand` and `productModel`, `faultDescription`, optional `symptoms` (up to 12) and `errorCodes` (up to 12).

The service builds a retrieval query from the submitted fault context and invokes the RAG assistant with up to six approved technical chunks. The response returns the diagnosis text, source citations, `grounded` and an explicit disclaimer that the result is preliminary and must be verified by a qualified technician. The model is instructed to describe only evidence-supported possible causes as hypotheses, not definitive diagnoses.

## 17. R5.7-R5.9 — Tool Calling and Product Passport Assistant

### POST /api/v1/product-passport/{productId}/ask

Customer-authenticated endpoint. Requires:
- RS256 JWT validated against Identity Service JWKS.
- Matching issuer and `fixforward-api` audience (configurable).
- `ROLE_CUSTOMER` in the JWT `roles` claim.
- A UUID `userId` claim.

Request body:

```json
{
  "question": "What warranty information is recorded for this product?"
}
```

The assistant registers a request-scoped Spring AI `@Tool` named `get_current_product_passport`. It accepts no model-supplied product ID. Its product ID is fixed from the authenticated request route, and it forwards the original customer JWT to Product Service:

`GET {PRODUCT_SERVICE_BASE_URL}/api/products/{productId}/passport`

Product Service validates the same customer JWT and checks that the product belongs to the authenticated `userId`. A guessed or unowned product ID therefore cannot be used to retrieve another customer's passport. The assistant refuses to return a grounded answer if the tool was not successfully invoked.

Response fields: `productId`, `answer`, `productDataRetrieved`, `grounded` and `disclaimer`.

### Security boundary

- AI Service validates the customer JWT before tool invocation.
- Product Service remains the source of truth for product ownership and returns only the requested owner's passport.
- The model receives no arbitrary product-ID parameter.
- Product descriptions and service-history text are treated as untrusted content.
- The assistant cannot modify the passport, approve warranty claims or confirm a repair diagnosis.

Configuration:
- `JWT_JWKS_URI` (default `http://localhost:8080/oauth2/jwks`)
- `JWT_ISSUER` (default `http://localhost:8080`)
- `JWT_AUDIENCE` (default `fixforward-api`)
- `PRODUCT_SERVICE_BASE_URL` (default `http://localhost:8082`)

### Verification boundary

Unit tests cover diagnosis query construction, grounding propagation, fixed product scope, customer-token forwarding and refusal when the tool is not called. A full end-to-end ownership test still requires Identity Service and Product Service with a valid customer token plus both an owned and an unowned product.


## 18. R5.10-R5.11 — OpenAI Vision and product identification

### POST /api/v1/product-identification

Content type: `multipart/form-data`. Requires a valid Identity-issued customer JWT with `ROLE_CUSTOMER`.

Parts:
- `image` (required): JPEG, PNG or WebP; maximum 8 MB.
- `question` (optional): maximum 500 characters.

The AI Service sends the uploaded bytes as a base64 data URL to OpenAI Chat Completions using the configured vision model. It does not accept a remote image URL and does not persist the image. The provider response is parsed as structured JSON and validated for a non-empty visual description and confidence in the inclusive range 0.0–1.0.

Response fields:
- `identification.category`
- `identification.brand` and `identification.model` (may be null when not visibly supported)
- `identification.confidence`
- `identification.visualDescription`
- `identification.visibleEvidence`
- `identification.alternatives`
- `identification.caveats`
- `customerConfirmationRequired` (always true)
- `disclaimer`

The model is instructed not to guess serial numbers, ownership, warranty, authenticity, purchase date or hidden specifications. Customers must confirm the suggested category/brand/model before the result is used for product registration.

Configuration:
- `OPENAI_VISION_API_KEY` (required for live requests)
- `OPENAI_VISION_MODEL` (default `gpt-4o-mini`)
- `OPENAI_VISION_BASE_URL` (default `https://api.openai.com`)

The vision API key is independent of `OPENAI_API_KEY` used for embeddings and the Groq key used for chat. CI mocks the provider and does not need a live key.


## 19. R5.12-R5.13 — Repair progress assistant

### Event consumer

The AI Service consumes the Booking and Job Service `RepairJobStatusChanged` v1 event from `fixforward.events` using routing key `repair-job.status-changed.v1`. It validates `eventType`, `schemaVersion` and all required identifiers/status fields, then stores the event in `ai_repair_progress_events`. The primary key is `eventId`, so duplicate broker deliveries are idempotent. Invalid or unsupported events are rejected to the configured dead-letter queue after the shared bounded listener retry policy.

The stored status event is an authoritative status-history snapshot, not a copy of the Booking Service database.

### POST /api/v1/repair-progress/{repairJobId}/ask

Requires a valid Identity-issued customer JWT with `ROLE_CUSTOMER`, matching issuer/audience, and a UUID `userId` claim. The query filters by both `repairJobId` and the authenticated customer ID. The model receives only matching status transitions. No matching records returns an ungrounded response without a model call.

The assistant explains only recorded status transitions. It must not invent appointment times, technician names, completion dates, causes of delay, costs, or actions absent from the event stream. It does not replace Booking Service as the system of record.


## 20. R5.14 — Owner-scoped Spring AI Chat Memory

- `POST /api/v1/conversations` creates a conversation owned by the authenticated customer.
- `POST /api/v1/conversations/{conversationId}/ask` accepts a question and uses Spring AI `MessageChatMemoryAdvisor`.
- The memory key is composed from the authenticated owner UUID and conversation UUID. The JDBC ChatMemory adapter checks ownership on every read/write/clear and serializes message sequence allocation by locking the conversation row.
- A conversation UUID belonging to another customer returns an authorization failure; memory is never loaded by conversation UUID alone.

## 21. R5.15 — Maintenance recommendations

### POST /api/v1/maintenance-recommendations/{productId}/ask

Requires a customer JWT with `ROLE_CUSTOMER`. The request-bound tool forwards the customer's original bearer token to Product Service and returns only maintenance, repair and inspection history for the route-bound product. The model cannot supply product IDs or user IDs. The assistant distinguishes general suggestions from manufacturer instructions and does not invent schedules, intervals or due dates.

## 22. R5.16 — Prompt versioning

Flyway V10 creates `ai_prompt_templates`, with immutable `(prompt_key, version)` rows and a partial unique index enforcing at most one active version per prompt key. The application resolves active versions by prompt key. New prompt versions are introduced through reviewed migrations; changing a prompt does not overwrite its history.

## 23. R5.17 — AI evaluation

Offline evaluation tests verify:
- a grounded RAG response includes a citation to a retrieved source;
- a response without a retrieved-source citation is not marked grounded;
- no relevant source means no model call;
- private customer metadata is excluded from the public technical corpus.

These deterministic tests validate safety and grounding contracts. They do not claim a live provider's answer quality or replace human review of model outputs.
