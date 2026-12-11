# F-010 Delivery Evidence Data Model

This feature creates evidence artifacts, not product tables or a new database
schema. Existing business data remains owned by the backend and is exercised
only in an isolated PostgreSQL 18 environment.

## Evidence records

| Record | Fields | Relationships and validation |
|---|---|---|
| Endpoint coverage case | Stable case key (`method + path`), optional `operationId`, role/preconditions, controlled input, expected status/schema, expected persistent effect, execution state and evidence reference. | One case maps to one operation in the current `api/openapi.yaml`; every operation is represented. Recount and compare the inventory when implementation starts. |
| Verification run | Exact command or review activity, date/runtime context, pass/fail/skip/blocked/not-run result, counts, coverage measurements if produced, sanitized evidence location. | Multiple runs can verify one acceptance criterion. A failed or partial run cannot be reported as a successful full verification. |
| AI test review | Prompt intent, generated suggestion/reference, human decision (accepted/changed/rejected), rationale, resulting test change and reviewer confirmation. | Every AI-assisted test change is traceable to a requirement and a human review decision. Keep generated text and test data free of secrets/private data. |
| Security finding | Finding ID, severity, affected area, evidence, disposition, remediation owner/status and verification result; release-blocking flag where applicable. | A disposition is explicit; unresolved findings remain visible. Evidence is sanitized and does not reproduce secrets or private user data. |
| Delivery evidence bundle | Links to verification, API collection/results, security review, updated documentation, PR state/reference and demonstration location/status. | Each required item is linked or explicitly identified as blocked by authorization/prerequisite. External publication/upload is not implied by a local reference. |

## State and data handling

```text
Endpoint case: planned -> passed | failed | blocked | not-run
Finding: open -> disposition-recorded -> remediation-verified
AI suggestion: drafted -> accepted | changed | rejected
Delivery item: planned -> locally-prepared -> shared (only after approval)
```

- Store reviewable text reports and placeholder collection settings in the
  repository. Keep generated coverage output under ignored build/report
  directories.
- Use generated synthetic identities and disposable data. Do not retain a
  database dump or raw response body as evidence.
- Never store PAN/CVV, passwords, session/CSRF values, tokens, real personal
  data or database credentials in the collection, reports, logs or recording.
- A missing role, unavailable prerequisite or unrun check is a status, not a
  pass. Distinguish blocked from not-run and state the reason.
- There are no new product persistence entities, migrations or API response
  models in this feature.
