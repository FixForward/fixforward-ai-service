# fixforward-ai-service
AI orchestration microservice for FixForward, responsible for AI task orchestration, prompt templates and versions, mandatory repair assessments, RAG pipelines, embeddings, vector retrieval, AI tools, conversations, messages, vision workflows, structured outputs and AI evaluation records.

<!-- R4.1 FOUNDATION -->
## R4.1 - AI Service Foundation

Central AI orchestration microservice for FixForward, built on Java 21 and Spring Boot 4.2.0.

### Current foundation
- Spring Boot application entry point
- Spring MVC HTTP runtime
- Actuator health and info endpoints
- Bean Validation dependency
- Application context smoke test

### K3.14 integration target
The AI Service will provide reusable, validated structured extraction for invoice and warranty OCR text. Document Service remains responsible for document ownership, object storage, OCR and document metadata. AI output remains unverified until customer confirmation.

### Local configuration
Copy .env.example to .env for local overrides. Do not commit .env, API keys, database passwords or access tokens.

### Health check
GET /actuator/health

### Implementation boundary
R4.1 establishes the application foundation only. PostgreSQL and Flyway, Spring AI and OpenAI, ChatClient, extraction prompts, structured response DTOs and validation follow in their planned R4 increments. The document-extraction API is not final until the joint REST contract and service-authentication agreement are approved.

<!-- R4.2 POSTGRESQL FLYWAY -->
## R4.2 - PostgreSQL and Flyway

- Dedicated database: `fixforward_ai_db`.
- Dedicated database role: `fixforward_ai_user`.
- Local credentials are stored only in the Git-ignored `.env` file.
- Flyway migrations are loaded from `classpath:db/migration`.
- Hibernate schema mode is `validate`; Flyway owns schema changes.
- R4.2 applies a non-domain baseline only. AI task, assessment, conversation and message tables are reserved for R4.10/R4.11.

<!-- R4.3 SPRING AI INTEGRATION -->
## Spring AI integration (Raja R4.3 / master roadmap R4.4)

- Spring AI BOM: `2.1.0`.
- OpenAI model starter: `spring-ai-starter-model-openai`.
- Spring AI 2.1.x is aligned with Spring Boot 4.2.x.
- No OpenAI API key is stored or configured in this increment; provider credentials and model properties are handled in the next R4 task.
- No ChatClient bean, prompts, structured-output DTOs, AI entities or external model calls are introduced in this dependency integration increment.

## OpenAI API configuration

The AI service uses the official OpenAI API through Spring AI's OpenAI model starter.
Configure `OPENAI_API_KEY` in the local, Git-ignored `.env` file and select the chat model with `OPENAI_CHAT_MODEL` (default: `gpt-4o-mini`). Chat and embeddings use the official OpenAI endpoint. Vision uses the separately configured `OPENAI_VISION_API_KEY`.
Never commit `.env`, print API keys, or include credentials in logs. Offline tests do not make live API calls.

<!-- R4.5 CHATCLIENT -->
## Shared Spring AI ChatClient (Raja R4.5 / master roadmap R4.6)

- A single Spring-managed `ChatClient` bean is provided by `AiChatClientConfiguration`.
- The bean uses Spring AI auto-configuration and the configured official OpenAI provider endpoint.
- Provider credentials remain in the Git-ignored local `.env` file; never log or commit them.
- This increment creates the shared client only. Task-specific prompts and structured extraction are implemented in later R4 tasks.
- Tests verify application-context bean availability and do not send a live model request.
## R4.6 Reusable Document Extraction Prompts

The AI Service now contains separate reusable system prompt resources for invoice and warranty OCR text under `src/main/resources/prompts/document/`.

`DocumentExtractionPromptService` reads these static UTF-8 prompt resources literally (so the JSON output contract remains intact) and prepares user prompt content with OCR text explicitly delimited as untrusted source data. The prompts prohibit guessing or fabricating missing values and require customer review before extracted information is treated as verified.

This increment prepares prompts only. Structured response mapping, DTOs, model invocation, response validation, persistence, and the cross-service API are handled by later R4/K3 tasks after the shared API contract and service-authentication design are agreed.

<!-- R4.7 STRUCTURED OUTPUT -->
## R4.7 Structured Output (Raja individual plan)

- `StructuredOutputService` maps a completed Spring AI `ChatClient` response to a caller-supplied Java type through `.call().entity(responseType)`.
- Invoice and warranty prompt templates from R4.6 are ready to be supplied as the system prompt and user prompt.
- This increment intentionally does not define the final invoice/warranty response DTOs; those are R4.8.
- Request checks and empty-result checks are included. Business/schema validation, evidence checks, and retry policy are R4.9.
- Provider-native JSON Schema mode is not enabled for the configured OpenAI chat model. This uses Spring AI prompt-based structured mapping; output must still be validated before persistence.
- Unit tests use a mocked `ChatClient` and do not connect to PostgreSQL or make live OpenAI requests.

<!-- R4.8 AI RESPONSE DTOS -->
## R4.8 AI Response DTOs (Raja individual plan)

- `DocumentExtractionRequest` carries `documentId`, `documentType` (`INVOICE` or `WARRANTY`), and OCR `extractedText` from Document Service.
- `DocumentExtractionResponse` returns the same correlation ID/type, schema version, and typed extraction fields.
- Text fields carry `value`, advisory `confidence`, and source `evidence`; warranty period uses an integer-valued field.
- `purchasePrice` is represented as a decimal string; date values use ISO-8601 `yyyy-MM-dd` strings.
- Missing or ambiguous facts remain null. AI output is pending customer confirmation and is not verified product data.
- This increment defines DTOs only. REST endpoint agreement/authentication (J2.4/J2.9) and business validation (R4.9) remain separate tasks.

<!-- R4.9 AI RESPONSE VALIDATION -->
## R4.9 AI Response Validation (Raja individual plan)

- Validates request/response correlation (`documentId` and `documentType`) and supported schema version.
- Validates Bean Validation constraints, confidence range, and null semantics for missing values.
- Requires evidence excerpts to be present in the submitted OCR text after whitespace/case normalization.
- Validates ISO dates, non-negative decimal purchase price, three-letter currency codes, positive warranty periods, and warranty date ordering.
- Does not persist data, call a provider, or mark AI output as verified. Customer confirmation remains required.
- Cross-service endpoint/authentication remain subject to the joint API contract and authentication propagation decisions.

## K3.14 / J2.4 / J2.9 — Internal Document Extraction API

### Contract and approval status

The AI Service implements the proposed internal invoice/warranty extraction API. Kashyap has approved the core REST method, path, request/response fields and extraction semantics. Raja's approval is still pending, so the cross-service contract is not yet jointly approved or production-final.

Tracking records:
- J2.4 REST API contract: https://github.com/FixForward/fixforward-infrastructure/issues/1
- J2.9 authentication alignment: https://github.com/FixForward/fixforward-infrastructure/issues/2
- AI Service implementation PR: https://github.com/FixForward/fixforward-ai-service/pull/2

### Endpoint

- Method: `POST`
- Path: `/api/v1/document-extractions`
- Content-Type: `application/json`
- Caller: Document Service
- Receiver: AI Service

### Request

`DocumentExtractionRequest` contains:
- `documentId`: required UUID.
- `documentType`: `INVOICE` or `WARRANTY`.
- `extractedText`: non-empty OCR text supplied by Document Service.

Example:

```json
{
  "documentId": "ce197bb3-7397-4bc8-b444-d854c0af10cb",
  "documentType": "INVOICE",
  "extractedText": "Invoice Number: FF-1001\\nPurchase Date: 2026-11-30"
}
```

### Response

`DocumentExtractionResponse` contains `documentId`, `documentType`, `schemaVersion` and `fields`.

`DocumentExtractionFields` contains:
- Text-valued fields: `brand`, `productCategory`, `modelNumber`, `serialNumber`, `purchaseDate`, `purchasePrice`, `currency`, `warrantyStartDate`, `warrantyEndDate`, `coverageDetails` and `exclusions`.
- Integer-valued field: `warrantyPeriodMonths`.

Each present field contains `value`, advisory `confidence` and source `evidence`. Text field values are strings; `warrantyPeriodMonths.value` is an integer.

### Validation and business semantics

- Missing or ambiguous values remain null; they must not be inferred or fabricated.
- When `value` is null, `confidence` and `evidence` must also be null.
- Present values require confidence between 0 and 1 and evidence found in the submitted OCR text.
- Dates use ISO-8601 `yyyy-MM-dd`.
- Purchase price is a decimal string; currency is a three-letter uppercase code.
- Warranty period, when present, is a positive integer number of months.
- AI output is advisory and remains pending customer confirmation. It is not verified Product Passport data.

### Service ownership

- Document Service owns document metadata, private storage, OCR, customer authentication and document-ownership checks.
- AI Service owns prompts, model orchestration and structured response validation.
- AI Service must not access the Document Service database or object storage.
- Document Service remains responsible for customer confirmation and persistence of confirmed information.

### Authentication — J2.9

The approved FixForward authentication architecture specifies OAuth2 client credentials for service-to-service communication, with individual service identities, short-lived access tokens and least-privilege permissions.

Kashyap has approved applying this architecture to Document Service → AI Service. Raja's integration approval and implementation details remain pending. The exact token issuer/endpoint, client registration, AI Service audience, least-privilege scope, token lifetime/renewal and signing-key/JWKS configuration must be agreed and recorded before production integration.

**Current implementation discrepancy:** this branch currently uses a static `X-Service-Token` / `AI_SERVICE_SHARED_TOKEN` filter. This is a prototype/local-development mechanism only and is not approved as the production service identity. It must be replaced with the agreed OAuth2 resource-server validation before production integration. The customer JWT is not forwarded for this internal extraction call; Document Service remains responsible for customer and document authorization.

### Error handling

- Current implementation returns HTTP 502 for AI provider failures and invalid structured model output.
- Current static service-token filter returns HTTP 401 for a missing/incorrect token and HTTP 503 when its server-side token is not configured.
- The common API error envelope remains subject to J2.8 agreement.

### Remaining joint decisions

- Raja's approval of the core J2.4 request/response contract.
- Maximum OCR text/payload size.
- Request timeout, retry and idempotency behaviour.
- Correlation/request ID requirements.
- J2.8 common error response alignment.
- OAuth2 token issuer, client registration, audience/scope, lifetime/renewal and validation-key distribution.

### Security requirements

- Never commit API keys, passwords, service credentials or `.env` files.
- Never log OCR source text, access tokens, service credentials or OpenAI API keys.
- Use HTTPS outside local development.
- Keep database ownership within each service.

### Approval record

- Kashyap: approved core J2.4 contract and J2.9 OAuth2 approach on 2026-12-01.
- Raja: pending.
- Status: partially approved; not production-final until joint approval and remaining details are recorded.

## Current implementation status (R4.15-R4.19)

The AI Service implementation includes assessment completion and failure
event publishing through a transactional outbox, AI usage logging,
Docker containerization, and GitHub Actions CI configuration.

Detailed API, event, usage logging, runtime, and integration documentation
is maintained in [docs/AI-API.md](docs/AI-API.md).

The documentation records implementation status and outstanding joint
integration decisions. It does not replace the jointly approved contracts.


## K6.14 — Internal lifecycle explanation API

The AI Service provides `POST /api/v1/lifecycle-explanations` for Lifecycle Service to request advisory narrative for an already-calculated assessment.

- Request fields: assessment ID, ISO currency and each deterministic option's type, feasibility, calculation status, rank, score, calculated value and evidence explanation.
- Response fields: overall summary, one narrative explanation per supplied option, limitations and a server-owned disclaimer.
- The model is instructed to explain only. It must not calculate or alter feasibility, values, scores, currencies or ranks.
- Response validation requires exact one-to-one option coverage and rejects numeric or currency claims in narrative fields. Deterministic values remain owned by Lifecycle Service.
- The endpoint is protected by the existing `X-Service-Token` prototype filter. This is development-only authentication, not production OAuth2. Do not expose this endpoint in a production environment until the agreed service-to-service OAuth2 resource-server boundary is implemented.
- Provider failures and invalid structured output return a safe HTTP 502 response. AI failure does not invalidate or replace the deterministic Lifecycle assessment.
- AI usage logging records operation and assessment correlation metadata only; prompts, source evidence and generated narratives are not persisted by usage logging.

Example local request shape (use synthetic data only):

```json
{
  "assessmentId": "11111111-1111-4111-8111-111111111111",
  "currency": "INR",
  "options": [
    {
      "type": "REPAIR",
      "feasible": true,
      "calculationStatus": "EVALUABLE",
      "rank": 1,
      "score": 100.00,
      "estimatedValue": 7500.00,
      "explanation": "Sourced repair and replacement evidence is available."
    }
  ]
}
```

This endpoint is advisory only. It does not authorize customer access, fetch Product or Quotation data, or make lifecycle decisions.


## R5.1-R5.5 — RAG, embeddings, pgvector and knowledge indexing

The first R5 increment adds a retrieval-augmented technical knowledge assistant.

- Spring AI 2.1.0 PGVector starter stores 1536-dimensional embeddings in PostgreSQL.
- Chat generation remains on the official OpenAI endpoint.
- Embeddings use OpenAI `text-embedding-3-small` through a separate `OPENAI_API_KEY`; this is intentionally independent of the chat provider.
- Flyway V8 enables `vector`, `hstore` and `uuid-ossp`, creates the pgvector HNSW index and stores knowledge-document indexing metadata.
- Knowledge indexing uses deterministic chunk IDs and Spring AI `VectorStore.upsert` so retries and re-indexing replace rows rather than duplicate them.
- Only `TECHNICAL_MANUAL`, `TROUBLESHOOTING_GUIDE` and `SAFETY_BULLETIN` sources enter the shared `PUBLIC_TECHNICAL` corpus. Customer documents and Product Passport records must not be placed in this shared corpus.
- Retrieval applies a public-technical metadata filter and the assistant cites source titles. If no sufficiently similar approved source is found, the model is not called and the answer is explicitly ungrounded.

### R5 endpoints (prototype/internal only)

- `POST /api/v1/knowledge-documents` — index an approved technical source.
- `POST /api/v1/knowledge-assistant/ask` — retrieve relevant excerpts and generate a grounded answer.

Both endpoints currently use the existing `X-Service-Token` prototype filter. This is not production OAuth2 or customer authorization. Do not expose them to customer clients until the joint authentication contract is implemented. Product-specific/private records and authorized business-data tools remain separate R5 work.

### Local pgvector

Start the local database using the R5 compose file:

```powershell
docker compose -f compose.r5.yml up -d
```

Set `OPENAI_API_KEY` in the ignored local `.env` file to enable live embeddings. Tests must use deterministic mocks and must not call external providers.


## R5.6-R5.9 — Fault diagnosis and authorized Product Passport tools

- `POST /api/v1/fault-diagnoses` accepts repair-request fault details from an internal caller and reuses the approved technical RAG corpus. Responses include retrieved source citations, a grounding flag and a technician-verification disclaimer. The endpoint uses the internal service-token filter.
- Spring AI tool calling is used for Product Passport retrieval.
- `POST /api/v1/product-passport/{productId}/ask` requires a valid customer RS256 JWT with the `ROLE_CUSTOMER` authority, issuer and audience validated against Identity Service.
- The request-scoped tool is bound to the product ID from the route and forwards the original customer bearer token to Product Service's existing `GET /api/products/{productId}/passport` endpoint. Product Service derives `userId` from the JWT and enforces ownership. The model cannot choose another product ID.
- The assistant refuses to mark its response grounded unless the Product Passport tool was actually invoked successfully.

The AI Service does not query Product Service's database. Configure `JWT_JWKS_URI`, `JWT_ISSUER`, `JWT_AUDIENCE` and `PRODUCT_SERVICE_BASE_URL` for the environment. This is a read-only assistant; it cannot update product records or approve warranty claims.


## R5.10-R5.11 — OpenAI Vision product identification

- `POST /api/v1/product-identification` requires a customer JWT and accepts an explicitly uploaded JPEG, PNG or WebP image (maximum 8 MB).
- Images are sent inline to the separately configured OpenAI Vision model. Arbitrary remote image URLs are not accepted, preventing server-side request forgery.
- Uploaded image bytes are not persisted by this feature and are not logged.
- The result contains a candidate category, brand/model when visibly supported, confidence, visual evidence, alternatives and caveats.
- The result always requires customer confirmation. Visual identification is not proof of serial number, ownership, authenticity, warranty or product registration.
- Configure `OPENAI_VISION_API_KEY` and optionally `OPENAI_VISION_MODEL` (default `gpt-4o-mini`). The vision credential is separate from the embedding credential.


## R5.12-R5.13 — Repair progress events and assistant

The AI Service consumes both legacy v1 and current v2 `RepairJobStatusChanged` payloads from Booking and Job Service:
- Exchange: `fixforward.events`
- Routing key: `repair-job.status-changed.v1`
- Queue: `fixforward.ai-service.repair-job-status-changed`
- Dead-letter exchange: `fixforward.events.dlx`
- Dead-letter queue: `fixforward.ai-service.repair-job-status-changed.dlq`

The routing key remains `repair-job.status-changed.v1` for compatibility; the payload schema version is validated independently. Events are persisted idempotently by `eventId`. The event stream stores the authoritative status transition, repair-job ID and customer ID; v2's additional provider and technician references are ignored by this assistant. The customer progress assistant requires an Identity-issued customer JWT and queries by both the requested repair-job ID and authenticated `userId`; it never returns another customer's event history. If no matching status events exist, it does not call the model and returns an ungrounded response.

Endpoint: `POST /api/v1/repair-progress/{repairJobId}/ask` with `{"question":"What does the latest status mean?"}`.

The assistant explains only recorded status transitions. Appointment details, technician identity, delay reasons and other fields are not inferred from this event contract.


## R5.14-R5.17 — Conversation memory, maintenance guidance, prompt versions and evaluation

- Customer conversations use Spring AI `MessageChatMemoryAdvisor` backed by the existing `conversations` and `conversation_messages` tables. Memory keys include both authenticated owner ID and conversation ID; reads, writes and clears enforce the owner scope.
- `POST /api/v1/conversations` creates a customer-owned conversation. `POST /api/v1/conversations/{conversationId}/ask` uses the authenticated customer's conversation history.
- `POST /api/v1/maintenance-recommendations/{productId}/ask` invokes a request-bound read-only tool that forwards the customer's JWT to Product Service and retrieves only maintenance, repair and inspection history. It cannot choose a different product ID.
- Maintenance guidance is advisory. The prompt explicitly prohibits inventing manufacturer service intervals or dates.
- Prompt versions are stored in `ai_prompt_templates`; each prompt key has at most one active version. Prompt version changes are database migrations, not silent edits to a running prompt.
- RAG evaluation fixtures and tests exercise source citation coverage, refusal without evidence and private-record exclusion. They do not replace live model-quality evaluation.


## Local R5 container stack

The repository includes `compose.r5.yml` for a local PostgreSQL/pgvector, RabbitMQ and AI Service stack. Copy `.env.example` to `.env`, fill the required local secrets, then run:

```bash
docker compose --env-file .env -f compose.r5.yml up --build -d
docker compose --env-file .env -f compose.r5.yml ps
```

The PostgreSQL and RabbitMQ containers have health checks and persistent named volumes. The AI Service starts only after both dependencies are healthy. The stack binds published ports to loopback; it is for local development and integration testing, not production deployment. Stop it with `docker compose --env-file .env -f compose.r5.yml down`. Add `-v` only when you intentionally want to delete the local database and broker data.


## Internal provider assessment summary (R9)

Matching Service may call `GET /internal/v1/assessments/{assessmentId}/provider-summary?repairRequestId={id}` using an RS256 machine token with `SCOPE_matching.read`. The endpoint verifies that the assessment belongs to the supplied repair request and that the AI task is completed. It returns only validated assessment fields needed for provider review: fault summary, possible causes, urgency, troubleshooting guidance, recommended next steps, safety warnings, confidence, uncertainty notes, fault category and required skills. It does not return prompts, provider/model metadata, usage records or customer identity. Enable the internal resource server and configure the Identity JWKS URI, issuer and `fixforward-internal-services` audience.

## Document Service structured extraction

The `POST /api/v1/document-extractions` endpoint is authenticated with Identity OAuth2 client credentials and requires `SCOPE_document.extract` when `OAUTH2_RESOURCE_SERVER_ENABLED=true`. Configure Identity issuer, JWKS URI and audience using the existing `IDENTITY_ISSUER`, `IDENTITY_JWKS_URI` and `OAUTH2_AUDIENCE` settings. In local environments where resource-server OAuth is disabled, the existing shared service-token filter still protects internal endpoints; production must enable OAuth2 and configure Document Service credentials in Identity.

The endpoint accepts at most 1 MiB of OCR text and requires `Idempotency-Key` and `X-Correlation-ID`. Completed results are stored in PostgreSQL by idempotency key so a retry or duplicate request returns the original result instead of invoking the model again. Do not store or log OCR text in the idempotency table or application logs.
