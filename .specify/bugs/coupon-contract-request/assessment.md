# Bug Assessment: Coupon Contract Conformance Request Is Incomplete

- **Slug**: coupon-contract-request
- **Created**: 2026-12-05
- **Source**: pasted text and focused F-004 test output
- **Verdict**: valid
- **Severity**: low

## Report (verbatim or summarized)

The F-004 selector reports `ContractConformanceTest.everyContractedOperationConforms` errors while validating `PUT /api/v1/cart/coupon`: the request has no `Content-Type` and no body, although the OpenAPI contract requires JSON.

## Symptom

The contract conformance test builds a request for every documented operation. Its `contractRequestBody` helper returns `null` for coupon preview, so the generated MockMvc request omits the required JSON content type and body. OpenAPI request validation fails before the response can be checked.

## Reproduction

1. Start the configured Podman machine and run the focused F-004 Maven selector.
2. `ContractConformanceTest.everyContractedOperationConforms` builds a `PUT /api/v1/cart/coupon` request.
3. The validator reports missing `application/json` and a missing required request body.

## Suspected Code Paths

- `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java:101` — only applies JSON content type and body when `contractRequestBody` returns a value.
- `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java:244` — the helper lacks a case for `PUT /api/v1/cart/coupon` and returns `null`.
- `api/openapi.yaml:662` — declares the coupon preview request body as required JSON using the `SetCartCoupon` schema.

## Root Cause Hypothesis

The exhaustive request factory does not provide a payload for the newly added coupon-preview operation, so the test violates the contract it is intended to validate. Confidence: high.

## Proposed Remediation

**Preferred**: Add a representative JSON body for `PUT /api/v1/cart/coupon` in `contractRequestBody`, for example a syntactically valid coupon code. Keep the operation's real authentication requirements; the test's purpose here is to validate the request/response contract, not to make the coupon operation public.

**Files likely to change**:
- `backend/src/test/java/com/bookworm/contract/ContractConformanceTest.java`

**Tests to add or update**:
- Rerun `everyContractedOperationConforms` and confirm the coupon request passes OpenAPI request validation and the response conforms.

## Risks & Considerations

- Use a syntactically valid body so the validator reaches response validation; the application may still correctly return an authentication response for this protected operation.
- Do not change the OpenAPI requirement or relax conformance validation to hide the missing test payload.

## Open Questions

- None identified.
