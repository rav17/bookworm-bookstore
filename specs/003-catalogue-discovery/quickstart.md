# F-003 Validation Guide

**Spec**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)  
**Status**: Backend API implementation complete. Automated acceptance and regression scenarios passed in full backend verification; no live-server/manual UI run was performed. F-009 owns the UI.

The automated API acceptance and regression scenarios have passed; the manual smoke-test procedures below are documented for future local runs and were not performed against a separately started server. The pre-change baseline is recorded in [research.md](./research.md).

## Prerequisites

- JDK 25 and the committed Maven Wrapper.
- Podman running with the repository's configured Testcontainers connection.
- PostgreSQL 18 for database-backed test execution.
- From `backend/`, the required database settings for local application startup are supplied through the environment as documented in the [runbook](../../docs/runbook.md).
- No frontend is required; F-009 owns the React UI.

## Build and contract verification

From `backend/`, run:

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

Observed verification:

- OpenAPI generation, contract validity/conformance, handler-drift, module-boundary, migration, security, and catalogue integration checks passed.
- `.\mvnw.cmd -B -ntp -o clean verify` completed with 348 tests, 0 failures, 0 errors, and 0 skipped.
- API acceptance scenarios were exercised through PostgreSQL-backed integration tests and contract/security tests. The manual HTTP/UI procedures below remain available but were not run against a separately started server.

## API acceptance scenarios

Against the locally running backend, validate the following public GET operations. All are expected to work without a member session and return the shared `X-Correlation-Id` header.

1. `GET /api/v1/categories` returns exactly 20 categories in stable display order.
2. `GET /api/v1/publishers` returns the curated publishers; selecting one and using `GET /api/v1/books?publisherId=<uuid>` returns only that publisher's books.
3. `GET /api/v1/books?q=<term>&categoryId=<uuid>&language=<code>&format=<code>&minPrice=<amount>&maxPrice=<amount>&page=0&size=20&sort=title,asc` returns only books matching all supplied filters.
4. Repeat with `sort=price,asc` and `sort=price,desc`; tied prices remain stable because book ID is the final order key. A book with multiple formats is included only when the same format row satisfies the selected format and price range.
5. `GET /api/v1/books/<uuid>` returns required detail fields, all format prices, an availability boolean, and the catalogue-supplied delivery date labelled as an estimate rather than a guarantee. When biography, rating, copies-sold, or delivery-date data is absent, the eventual consumer identifies it as unavailable instead of fabricating a value.
6. `GET /api/v1/books/<uuid>/related` returns curated related books in order, or an empty list for a known book with none.
7. `GET /api/v1/home` returns populated curated sections, omits empty sections, and is identical for a visitor and a signed-in member when the catalogue state is unchanged.

## Negative and boundary scenarios

- Invalid UUID, negative page, size 0 or greater than 100, unsupported sort, query longer than 100 characters, negative price, or `minPrice > maxPrice` returns a 400 shared Problem response with no SQL/internal detail.
- A syntactically valid but unknown book UUID returns 404; a search/filter with no match returns a successful empty page.
- A search term containing SQL punctuation and LIKE wildcard characters is handled as data, not executable SQL or an unintended wildcard pattern.
- A book with zero available quantity is returned with `available: false`; the exact quantity is not exposed.
- Anonymous GETs succeed. Non-catalogue protected routes remain denied to anonymous callers, and no catalogue mutation route is introduced.
- Related lists exclude the source book; missing home-section content does not produce an empty visible section.

## Database and query-plan checks

- Test migration from an empty PostgreSQL 18 database and upgrade from the existing V2 schema. Confirm a second startup is a no-op and Hibernate validates the schema.
- Review `EXPLAIN` for representative text and filter queries after loading the curated seed. Record the observed plan; do not require a particular index scan when PostgreSQL correctly chooses a sequential scan for a small dataset.
- Use only PostgreSQL-backed persistence tests; H2 is not an acceptable substitute.

The representative seeded text + EBOOK price-filter query plan used `idx_book_format_search` for the price bounds and primary-key lookups for matching books, formats, and stock. Publisher and author lookups used sequential scans on the small seed. `EXPLAIN (ANALYZE, BUFFERS)` returned one row with 37 shared buffer hits, 1.697 ms planning time, and 0.340 ms execution time; no latency target or required index choice is implied.
