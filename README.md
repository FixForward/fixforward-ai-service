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

## Groq API configuration

The AI service uses Groq through Spring AI's OpenAI-compatible client.
Configure `GROQ_API_KEY` in the local, Git-ignored `.env` file.
Set `GROQ_CHAT_MODEL` to choose a model; the development default is `openai/gpt-oss-120b`.
The API base URL is `https://api.groq.com/openai/v1`.
Never commit `.env`, print API keys, or include credentials in logs. Offline tests do not make live API calls.

<!-- R4.5 CHATCLIENT -->
## Shared Spring AI ChatClient (Raja R4.5 / master roadmap R4.6)

- A single Spring-managed `ChatClient` bean is provided by `AiChatClientConfiguration`.
- The bean uses Spring AI auto-configuration and the configured OpenAI-compatible provider endpoint (currently Groq).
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
- Provider-native JSON Schema mode is not enabled for the configured Groq Llama model. This uses Spring AI prompt-based structured mapping; output must still be validated before persistence.
- Unit tests use a mocked `ChatClient` and do not connect to PostgreSQL or make live Groq requests.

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

## K3.14 / J2.4 / J2.9 â€” Internal document extraction API

The AI Service exposes `POST /api/v1/document-extractions` for Document Service only. The request contains `documentId`, `documentType` (`INVOICE` or `WARRANTY`), and the already-extracted OCR `extractedText`. The AI Service never reads Document Service storage or database and does not receive customer credentials.

Document Service must authenticate the customer, enforce document ownership, and retrieve OCR text before making this call. The response contains the same `documentId` and `documentType`, schema version `1`, and typed invoice/warranty fields with confidence and evidence. The AI Service assigns correlation values itself rather than asking the model to generate them. All extracted values remain advisory and pending customer confirmation.

### Internal service identity (J2.9)

Both local services use the same high-entropy `AI_SERVICE_SHARED_TOKEN`, stored only in their Git-ignored `.env` files. Document Service sends it in the `X-Service-Token` header. The AI Service compares it in constant time and fails closed if it is missing or incorrect. Do not forward the customer's JWT. For non-local deployment, use HTTPS/private networking and a managed secret store with a rotation procedure; the local shared token is the development service identity.

The shared error-envelope format remains subject to the separate joint J2.8 decision. Until then, this endpoint uses HTTP status semantics and Spring Problem Details for AI provider/validation failures. Never log OCR source text, the service token, or the Groq API key.

### Local configuration

- AI Service: `fixforward.security.service-token=${AI_SERVICE_SHARED_TOKEN:}`
- Document Service: `AI_SERVICE_BASE_URL=http://localhost:8084`
- Both `.env` files: same `AI_SERVICE_SHARED_TOKEN` value (generated locally by the K3.14 setup script)

### Contract request example

```json
{
  "documentId": "ce197bb3-7397-4bc8-b444-d854c0af10cb",
  "documentType": "INVOICE",
  "extractedText": "Invoice Number: FF-1001\\nPurchase Date: 2026-11-30"
}
```

The response shape is the existing `DocumentExtractionResponse` DTO. Document Service must validate the response again and persist it as `AWAITING_CONFIRMATION`; it must not write verified Product Passport data in K3.14.
