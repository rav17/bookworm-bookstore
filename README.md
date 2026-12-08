# Book Worm Bookstore

An e-bookstore capstone built incrementally with a contract-first backend.
The implemented backend spans **F-001: Platform Foundation** through
**F-008: Personalisation & Engagement**. **F-009: Frontend Shopping** is in
progress: the React storefront's first slice (catalogue discovery, product
detail and guest add-to-basket) is implemented. Sign-in, basket management,
checkout and order-history screens are not yet built.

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
records each view's scope, evidence, validation, and acceptance status. Stage 1
views, the Stage 2 logical-components view, the F-008 sequences, the security
viewpoint, and the architecture-on-a-page are accepted through F-008; the
architecture-on-a-page summarizes F-001 through F-008.
See the [editable Draw.io
source](docs/architecture/solution/current/architecture-on-a-page.drawio).
Interactive editing verification remains unperformed.

![Book Worm current architecture at a glance](docs/architecture/solution/current/architecture-on-a-page.png)

The [accepted deployment-units view](docs/architecture/solution/current/deployment-units.drawio)
intentionally omits host, provider, and production placement.

Local secrets, build output, raw logs, generated knowledge graphs, IDE workspace
state, and the original course slide deck are not published. CI, deployment,
and reviewer access remain separate delivery steps.

Licenses for bundled workflow tooling and the Maven Wrapper are retained in
[third-party notices](third-party/README.md); no application license has been selected.
