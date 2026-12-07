# Quotation Analysis API

## Purpose

Quotation Service calls AI Service for advisory analysis of an already-persisted quotation. Quotation Service remains authoritative for quotation persistence, ownership checks, itemised values, currency, tax, totals, comparison and acceptance. AI Service does not mutate quotation data or make an acceptance decision.

## Endpoint

`POST /api/v1/quotation-analyses`

Content type: `application/json`.

The endpoint is an internal service-to-service API. The current development implementation uses `X-Service-Token`; this is a prototype shared-token mechanism only, not production OAuth2. Do not expose it publicly. Production use is blocked until the joint OAuth2 resource-server contract and implementation are approved.

### Request

```json
{
  "quotationId": "11111111-1111-4111-8111-111111111111",
  "repairRequestId": "22222222-2222-4222-8222-222222222222",
  "currency": "EUR",
  "subtotal": 165.00,
  "tax": 33.00,
  "total": 198.00,
  "items": [
    {
      "kind": "PART",
      "description": "Replacement pump",
      "quantity": 1,
      "unitPrice": 120.00,
      "lineTotal": 120.00
    },
    {
      "kind": "LABOUR",
      "description": "Installation",
      "quantity": 1,
      "unitPrice": 45.00,
      "lineTotal": 45.00
    }
  ]
}
```

All IDs, monetary values, currency and itemised lines are supplied by Quotation Service. AI Service treats item descriptions as untrusted data and does not retrieve or infer additional provider or market information.

### Response

```json
{
  "summary": "The quotation contains one parts line and one labour line.",
  "priceAssessment": "The pump is the larger line item. The supplied subtotal, tax and total are shown for reference; no market-price comparison was supplied.",
  "valueAssessment": "The available information is insufficient to assess warranty coverage or long-term value.",
  "risks": ["No warranty duration is stated in the quotation."],
  "questionsForProvider": ["What warranty applies to the replacement pump and installation?"],
  "recommendation": "Ask the provider to clarify warranty coverage before deciding.",
  "disclaimer": "AI-generated guidance is advisory only. Verify prices and terms with the provider before deciding."
}
```

The response is advisory. It must not override deterministic totals, rank providers without comparable evidence, diagnose repair safety, or accept/reject a quotation.

### Errors

- `400`: request validation failed.
- `401`: missing or invalid development service token.
- `503`: development service token is not configured.
- `502`: model provider failure or incomplete structured analysis.

## Ownership and security

Quotation Service must perform customer/quotation authorization before calling AI Service and send only the quotation fields required for analysis. It must not forward a customer JWT. The current shared-token header is not production-grade service identity. OAuth2 issuer, audience, scopes, JWKS, token lifetime and client configuration remain a joint integration prerequisite.

## AI usage logging

The operation is recorded as `QUOTATION_ANALYSIS`. Usage logs contain operational metadata only; quotation prompt content and model response text are not written to usage logs.
