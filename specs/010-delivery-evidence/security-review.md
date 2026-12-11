# F-010 Scoped Security Review

**Review date**: 2026-12-10  
**Scope**: Delivery changes and available F-001–F-009 security evidence,
reviewed against [engineering standards](../../docs/engineering-standards.md)
and [runbook scan guidance](../../docs/runbook.md). This is a scoped
verification review, not a penetration test or a certification of the
application.

## Review results

| ID | Area / severity | Evidence | Disposition |
|---|---|---|---|
| SR-001 | Secret scan alerts; informational | Gitleaks 8.30.1 scanned a password-free copy of 766 tracked/unignored files and the outgoing `main` history, with 100% redaction. Each scan reported five `generic-api-key` matches: two deterministic UUID idempotency-key test fixtures, two explicit fake password sentinels used by startup/configuration redaction tests, and the documented `invalid-credentials` error code in the F-002 plan. The matching historical entries are the same reviewed test/documentation values. | Reviewed false positives; no live credential or token identified. No source suppression or history rewrite made. Redacted temporary reports were removed after review. |
| SR-002 | Backend dependency scan; not assessed | `NVD_API_KEY` was absent from the current shell. | Maven Dependency-Check was not run. Do not treat the historical F-001 scan as current evidence or claim the backend dependency set is vulnerability-free. |
| SR-003 | Elevated operations; blocked | The isolated API environment did not contain a test `ADMIN` with `shipping:manage`. | Three operations remain blocked; no privileged identity was provisioned. See [endpoint results](./endpoint-results.md). |
| SR-004 | Frontend dependencies; no findings in the selected scan | `npm audit` from `frontend/` exited successfully and reported **0 vulnerabilities**. | No remediation required for this scan. This does not replace the unrun backend dependency scan. |
| SR-005 | Demo privacy; reviewed | The 22-second recording was reviewed at sampled frames and against the complete scripted flow. It contains only synthetic catalogue, account, address, order, and mock-payment data; no real card/bank/wallet credentials, session/CSRF values, or production data were used. | Approved for local handoff only. The video remains outside the repository and was not uploaded. |

## Controls reviewed

- Backend deny-by-default authorization, member/address ownership, cookie
  session and CSRF controls, authentication throttling, security headers, and
  generic credential failures have existing focused tests, including
  `SecurityDenyByDefaultTest`, `MemberAccessControlTest`,
  `MemberAddressIntegrationTest`, `MemberAuthenticationRateLimitTest`,
  `SecurityHeadersTest`, and `OrderHistorySecurityTest`.
- Frontend session/privacy and payment-flow coverage includes
  `auth-session.spec.ts`, `privacy-session.spec.ts`, and
  `checkout-payment.spec.ts`. The F-010 test additions assert recovery-data
  cleanup on sign-out and its storage-error path; see
  [AI test review](./ai-test-review.md).
- The local demonstration used the application's explicitly simulated
  payment outcome and showed its warning not to enter real payment
  credentials.
- The collection's three privileged shipping/return operations were not
  attempted without their required role. No API execution used production
  data or a shared database.

## Secret-scan commands

The working-tree scan used the repository's tracked and non-ignored files in a
temporary password-free copy. Both reports used `--redact=100`; raw matches
and report contents were not included in this repository.

```powershell
gitleaks directory <password-free-copy> --redact=100 --report-format json --report-path <temporary-report>
gitleaks git --log-opts=main . --redact=100 --report-format json --report-path <temporary-report>
```

The commands exited 1 because the five heuristic matches described in SR-001
were reported. They were reviewed and classified; exit 1 is not represented
as a clean scanner exit.

## Overall disposition

No confirmed live secret or exploitable vulnerability was identified by these
scoped checks. The review is **incomplete for dependency assurance** because
Maven Dependency-Check was not run, and 23 endpoint cases remain not run while
three elevated operations remain blocked. These limitations are explicit;
this report does not certify the application as security-clean.
