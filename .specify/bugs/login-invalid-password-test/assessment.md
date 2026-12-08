# Bug Assessment: Failed Sign-In Test Password Is Invalid

- **Slug**: login-invalid-password-test
- **Created**: 2026-12-05
- **Source**: pasted text and focused F-004 test output
- **Verdict**: valid
- **Severity**: low

## Report (verbatim or summarized)

The F-004 selector reports `CartSessionMergeIntegrationTest.failedAuthenticationDoesNotTransferGuestSelections` expected 401 `INVALID_CREDENTIALS`, but received 400 validation failure for the password length.

## Symptom

The test intends to exercise failed authentication after a guest cart has been populated, but submits `"wrong-password"`, which is shorter than the API's 15-code-point minimum. Request validation returns 400 before authentication or cart-transfer logic runs.

## Reproduction

1. Start the configured Podman machine and run the focused F-004 Maven selector.
2. `failedAuthenticationDoesNotTransferGuestSelections` posts the registered username with password `"wrong-password"` to `/api/v1/auth/session`.
3. The response is 400 `VALIDATION_FAILED`, so the intended 401 invalid-credentials path and the subsequent preservation assertions are not reached.

## Suspected Code Paths

- `backend/src/test/java/com/bookworm/cart/CartSessionMergeIntegrationTest.java:128` — contains the failed-authentication scenario and submits the too-short fixture.
- `api/openapi.yaml:1202` — declares the sign-in password's 15–128 Unicode code-point constraint.
- `backend/target/generated-sources/openapi/src/main/java/com/bookworm/contract/model/CreateSessionRequest.java:23` — generated request model applies `@CodePointLength(min = 15, max = 128)`.
- `backend/src/main/java/com/bookworm/member/web/AuthenticationController.java:60` — authentication only runs after the request model has passed validation.

## Root Cause Hypothesis

The fixture violates the request's minimum password length, so validation rejects it before the test reaches the intended failed-authentication behavior. The authentication implementation is not implicated by this result. Confidence: high.

## Proposed Remediation

**Preferred**: Replace the short fixture with a syntactically valid but incorrect password of at least 15 code points, then retain the expected generic 401 and guest-cart preservation assertions.

**Files likely to change**:
- `backend/src/test/java/com/bookworm/cart/CartSessionMergeIntegrationTest.java`

**Tests to add or update**:
- Update `failedAuthenticationDoesNotTransferGuestSelections` so it proves a valid-shaped wrong password does not transfer or clear guest selections.

## Risks & Considerations

- Keep the fixture non-secret and distinct from the registered member's password.
- Do not weaken the password constraint to accommodate a test fixture.

## Open Questions

- None identified.
