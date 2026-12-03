# Book Worm Bookstore

An e-bookstore capstone built incrementally with a contract-first backend.
The current slice is **F-001: Platform Foundation**; shopper features and the
React UI are planned, not yet implemented.

## Current foundation

- Java 25, Spring Boot 4.1, PostgreSQL 18, and the Maven Wrapper.
- OpenAPI 3.1 contract validation, generated interfaces, and drift checks.
- Database-backed health, Flyway migrations, standard problem responses,
  structured logging, and deny-by-default access.
- Unit, contract, architecture, and disposable PostgreSQL integration tests.

## Development

Follow the [runbook](docs/runbook.md) for prerequisites, local configuration,
startup, verification, and troubleshooting. With the documented Java and
container-runtime prerequisites available, run the full checks from `backend`:

```powershell
.\mvnw.cmd clean verify
```

## Project documentation

- [OpenAPI contract](api/openapi.yaml)
- [Solution roadmap](docs/solution-plan.md)
- [Engineering standards](docs/engineering-standards.md)
- [F-001 specification](specs/001-platform-foundation/spec.md)
- [Implementation tasks and verification evidence](specs/001-platform-foundation/tasks.md)

Local secrets, build output, raw logs, generated knowledge graphs, IDE workspace
state, and the original course slide deck are not published. CI, deployment,
and reviewer access remain separate delivery steps.

Licenses for bundled workflow tooling and the Maven Wrapper are retained in
[third-party notices](third-party/README.md); no application license has been selected.
