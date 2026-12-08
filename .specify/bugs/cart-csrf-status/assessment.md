# Bug Assessment: Guest Cart CSRF Test Expects the Wrong Status

- **Slug**: cart-csrf-status
- **Created**: 2026-12-05
- **Source**: pasted text and focused F-004 test output
- **Verdict**: valid
- **Severity**: low

## Report (verbatim or summarized)

The F-004 selector reports `CartControllerIntegrationTest.mutationsRequireCsrf` expected 403 `ACCESS_DENIED`, but the anonymous guest request returned 401 `AUTHENTICATION_REQUIRED`.

## Symptom

The test submits a guest cart mutation with only the CSRF cookie and expects `ACCESS_DENIED`. The configured access-denied policy maps anonymous denials to `AUTHENTICATION_REQUIRED`, so the test fails despite the write being rejected.

## Reproduction

1. Start the configured Podman machine and run the focused F-004 Maven selector.
2. `CartControllerIntegrationTest.mutationsRequireCsrf` sends `PUT /api/v1/cart/items/{bookFormatId}` with `CsrfCookie.cookieOnly()`.
3. The response is 401 `AUTHENTICATION_REQUIRED`; the test expects `ACCESS_DENIED`.

## Suspected Code Paths

- `backend/src/test/java/com/bookworm/cart/CartControllerIntegrationTest.java:133` — asserts `problem(ErrorCode.ACCESS_DENIED)` for the anonymous guest request.
- `backend/src/test/java/com/bookworm/support/CsrfCookie.java:45` — `cookieOnly()` deliberately omits the CSRF header.
- `backend/src/main/java/com/bookworm/platform/security/ProblemAccessDeniedHandler.java:12` — explicitly maps anonymous denied requests, including missing-CSRF requests, to 401 `AUTHENTICATION_REQUIRED`.
- `backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java:152` — permits guest item writes while CSRF remains enabled.
- `backend/src/test/java/com/bookworm/platform/security/SecurityDenyByDefaultTest.java:187` — expects 403 for a missing CSRF header when the caller is authenticated, consistent with the handler policy.
- `specs/004-cart-pricing/plan.md:35` — requires guest/member route access while keeping CSRF; it does not prescribe 403 for anonymous callers.

## Root Cause Hypothesis

The production security policy deliberately returns 401 for an anonymous request denied by the CSRF filter, while 403 is reserved for authenticated callers denied access. The F-004 test expects the authenticated-denial status for an anonymous guest. Confidence: high.

## Proposed Remediation

**Preferred**: Update the integration test to expect `AUTHENTICATION_REQUIRED` for the anonymous missing-header request, while retaining the follow-up assertion that the cart remains unchanged. This tests that the guest mutation is rejected without changing the established anonymous response policy.

Do not change the production access-denied handler unless product requirements explicitly require 403 for anonymous CSRF failures.

**Files likely to change**:
- `backend/src/test/java/com/bookworm/cart/CartControllerIntegrationTest.java`

**Tests to add or update**:
- Update `mutationsRequireCsrf` to assert the intended anonymous 401 response and unchanged cart.

## Risks & Considerations

- Changing the production handler to return 403 for anonymous requests would conflict with its documented behavior and could affect other endpoints.
- The test should continue to prove that the rejected write did not mutate the guest cart.

## Open Questions

- None identified from the reviewed F-004 plan and security handler.
