# F-008 Personalisation & Engagement: validation guide

**Status**: Implementation checks and results are tracked in [tasks.md](./tasks.md).  
**Plan**: [plan.md](./plan.md) | **Data model**: [data-model.md](./data-model.md)

## Prerequisites

- Java 25 and the repository Maven Wrapper.
- PostgreSQL 18 Testcontainers using the existing Podman-compatible setup
  documented in [runbook.md](../../docs/runbook.md).
- Run commands from `backend/`. Keep test output local; do not share raw
  Surefire reports without the repository's privacy review.

## Focused acceptance checks

After implementation, run from `backend/`:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Xms64m -Xmx1g'
$env:MAVEN_OPTS = '-Xmx512m -Duser.timezone=UTC'
.\mvnw.cmd -B -ntp -o "-Dtest=EntitlementAccessIntegrationTest,EngagementRecommendationIntegrationTest,EngagementReviewIntegrationTest,EngagementWishlistIntegrationTest,EngagementWriterFollowIntegrationTest,PersonalisationMigrationTest,ContractValidityTest,ContractConformanceTest,ModuleBoundaryTest" test
```

Expected: contract generation/validation succeeds; all selected tests pass
with zero failures, errors, or skips. Tests should use PostgreSQL 18 rather
than H2.

The focused scenarios must prove:

- Existing public books retain F-003 search/detail behavior; an
  entitlement-only book is absent from public search, related, and home
  results, and direct access without a valid grant returns the shared
  not-found response.
- A member with an active grant can browse/read the restricted book; missing,
  expired, and another member's grants do not authorize it.
- Recommendations use only the requester's qualifying order history, are
  deterministically ranked, exclude already-purchased/inaccessible books,
  and fall back to the existing `RECOMMENDED` section without modifying it.
- Review submission rejects non-purchasers, cancelled/expired/unpaid orders,
  invalid ratings, overlong text, and duplicate member/book reviews. Accepted
  reviews appear in the public review projection without member identifiers.
- Wishlist and writer-follow reads/writes are isolated by member; repeated
  PUT/DELETE operations are idempotent and a missing list item does not fail
  other entries.
- A fresh migration through V10 and an upgrade from V9 both validate against
  Hibernate mappings. The module-boundary test accepts only the new named
  Catalog/Order interfaces.

## Full backend verification

After focused checks pass, run:

```powershell
.\mvnw.cmd -B -ntp -o clean verify
```

Expected: full backend tests, generated API interfaces, migration checks,
contract checks, and architecture tests pass. Record the actual command,
result, and any unrun checks in `tasks.md` during implementation; do not mark
this planned guide as executed beforehand.

## Planning baseline already run

The [research record](./research.md) contains the actual 40-test dependency
baseline. That run does not verify F-008 behavior and is not a substitute for
the post-implementation checks above.
