# Book Worm Bookstore

An e-bookstore capstone built incrementally with a contract-first backend and
React storefront.
The implemented backend spans **F-001: Platform Foundation** through
**F-008: Personalisation & Engagement**. **F-009: Frontend Shopping** is
implemented through US1-US5: the React/TypeScript/Vite storefront supports
public discovery, account and session journeys, basket and address management,
checkout with mock payment, order history, and Buy Again. The implemented
[customer order lifecycle follow-up](specs/011-customer-order-lifecycle-ui/spec.md)
adds cancellation confirmation, physical-item return review, and separate
shipment/refund progress with read-only refresh. Eligibility and financial
outcomes remain server-owned. F-008 engagement screens remain deferred;
production hosting remains unspecified.

## Current foundation

- Java 25, Spring Boot 4.1, PostgreSQL 18, and the Maven Wrapper.
- OpenAPI 3.1 contract validation, generated interfaces, and drift checks.
- Database-backed health, Flyway migrations, standard problem responses,
  structured logging, and deny-by-default access.
- Member registration, cookie-backed sessions, profiles, and owner-scoped
  saved addresses.
- Public catalogue browsing/search, guest/member cart and pricing previews,
  checkout, order history/Buy Again, mock-only payments/refunds, cancellation,
  returns, local shipping estimates, and trusted manual shipment/return progress.
- Unit, contract, architecture, and disposable PostgreSQL integration tests.
- React 19 and TypeScript storefront (Vite) using types generated from the
  OpenAPI contract, with Vitest unit tests and Playwright browser and
  accessibility tests against a disposable backend and database.

## Development

Follow the [runbook](docs/runbook.md) for prerequisites, local configuration,
startup, verification, and troubleshooting. With the documented Java and
container-runtime prerequisites available, run the full checks from `backend`:

```powershell
.\mvnw.cmd clean verify
```

The storefront lives in `frontend` (Node.js 22.23.5 or later). The
[F-009 quickstart](specs/009-frontend-shopping/quickstart.md) covers
installation, local development against the backend, and the browser tests,
which start and remove their own PostgreSQL container and backend. From
`frontend`:

```powershell
npm ci
npm run test -- --run
npm run e2e
```

## F-010 delivery evidence

F-010 records coverage, API-operation results, the scoped security review, and
a local-only shopping demonstration. From `backend`, the final
`.\mvnw.cmd -B -ntp clean verify` passed **589 tests** with no failures,
errors, or skips. JaCoCo coverage was 63.25% instructions, 43.85% branches,
66.16% lines, 61.76% methods, and 95.25% classes. From `frontend`,
`npm run test:coverage` passed **85 tests across 15 files** (85.58%
statements, 79.89% branches, 86.43% functions, 85.71% lines); typecheck,
lint, build, and `npm audit` also passed, with 0 npm audit findings.

The Insomnia collection represents all **47** OpenAPI operations; 21 passed,
3 privileged operations were blocked for lack of an authorized operations
identity, and 23 were not run because their operation-specific fixtures or
sequences were not exercised. Maven Dependency-Check was not run because
`NVD_API_KEY` was unavailable. No coverage threshold is imposed. Full
commands, outcomes, limitations, and the local demo reference are in the
[F-010 verification report](specs/010-delivery-evidence/verification-report.md).

Related evidence: [API operation mapping](specs/010-delivery-evidence/contracts/api-operation-coverage.md),
[endpoint results](specs/010-delivery-evidence/endpoint-results.md),
[security review](specs/010-delivery-evidence/security-review.md), and
[validation quickstart](specs/010-delivery-evidence/quickstart.md). See the
[F-010 handoff status](specs/010-delivery-evidence/tasks.md#phase-7-convergence)
for the pull request. The demo remains local.

## Project documentation

- [OpenAPI contract](api/openapi.yaml)
- [Solution roadmap](docs/solution-plan.md)
- [Engineering standards](docs/engineering-standards.md)
- [F-001 specification](specs/001-platform-foundation/spec.md)
- [Implementation tasks and verification evidence](specs/001-platform-foundation/tasks.md)
- [F-002 specification](specs/002-member-access/spec.md)
- [F-002 implementation tasks](specs/002-member-access/tasks.md)
- [F-009 specification](specs/009-frontend-shopping/spec.md)
- [F-009 implementation tasks and verification evidence](specs/009-frontend-shopping/tasks.md)
- [F-010 specification](specs/010-delivery-evidence/spec.md)
- [F-010 implementation tasks and verification evidence](specs/010-delivery-evidence/tasks.md)
- [Customer order lifecycle UI validation and usage](specs/011-customer-order-lifecycle-ui/quickstart.md)
- [Customer order lifecycle UI tasks and verification](specs/011-customer-order-lifecycle-ui/tasks.md)

## Architecture diagrams

Ask the `architecture-diagrams` skill for an explicitly scoped solution-wide
current-state baseline. It presents applicable views and evidence for approval
before writing editable diagrams and an index, normally under
`docs/architecture/solution/current/`. Feature-scoped requests assess changes
to these shared views rather than creating competing high-level copies.
Separately approved feature-detail views link back to the shared baseline.

After a feature converges or a bug fix is verified, the supported agent
workflow invokes a read-only architecture-impact assessment. Diagram creation
and updates still require separate stage approval. This is an in-session
workflow, not a background watcher; missing evidence or a missing approved
baseline is reported rather than silently treated as up to date. Sources
and diagrams remain local. After updating Spec Kit integrations or extensions,
recheck the installed lifecycle instructions and shared diagram workflow.

Approved updates preserve unrelated architecture and update the shared index's
feature/bug-to-view mapping, evidence, and history. Changed views await
acceptance again; unchanged views retain their recorded acceptance.

The [shared current-state index](docs/architecture/solution/current/index.md)
records each view's scope, evidence, validation, and acceptance status. The
System Context, Architecture Overview, Logical Components, and Security
viewpoint incorporate the customer lifecycle UI follow-up and are accepted
with their recorded limitations. The Use Cases view is unchanged because its
existing goals cover the implemented journeys; existing Stage 2 sequences
retain their prior named-scenario scopes. The architecture-on-a-page,
previously accepted through F-009 and the customer lifecycle UI follow-up, now
also identifies the implemented F-012 member recommendations page. This
revision was accepted by the user on 2026-12-11 with the limitations recorded
in the shared architecture index.
See the [editable Draw.io
source](docs/architecture/solution/current/architecture-on-a-page.drawio).
The disposable Draw.io desktop copy displayed the diagram after its view was
reset; direct editing and saving in the editor remain unverified.

![Book Worm current architecture at a glance](docs/architecture/solution/current/architecture-on-a-page.png)

The [Deployment Units view](docs/architecture/solution/current/deployment-units.drawio)
now includes F-009's separately built browser storefront and its API
relationship to the existing backend. The user accepted this revision on
2026-12-11; the browser serving host and production placement remain
unspecified.

Local secrets, build output, raw logs, generated knowledge graphs, IDE workspace
state, and the original course slide deck are not published. CI, deployment,
and reviewer access remain separate delivery steps.

Licenses for bundled workflow tooling and the Maven Wrapper are retained in
[third-party notices](third-party/README.md); no application license has been selected.
