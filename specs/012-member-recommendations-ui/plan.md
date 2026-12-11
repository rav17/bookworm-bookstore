# Implementation Plan: Member Book Recommendations (F-012)

**Branch**: `main` (working branch; no feature branch created) | **Date**:
2026-12-11 | **Input**: [Approved CAT-09 storefront specification](spec.md)

**Status**: Design and tasks approved. Implementation was authorized, verified,
and accepted. Published in [PR #1](https://github.com/rav17/bookworm-bookstore/pull/1),
merged to `main` by @rav17 on 2026-12-11 (merge commit `9530e4f`). No reviewer
approval or comments were recorded.

## Summary

Give signed-in shoppers a Recommendations link leading to a private, read-only
list. Display the existing member service's ordered result with the catalogue's
book cards. The server alone selects personalized books or a curated fallback;
the browser cannot distinguish the two. No changes to the public home section.

## Technical Context

- **Target**: existing browser storefront, React 19, TypeScript 5.9, Vite 8,
  React Router 8, TanStack Query 5, generated OpenAPI types and openapi-fetch.
  Reuse [pinned packages and scripts](../../frontend/package.json); no new dependency.
- **Storage and scale**: no persistent client storage, database or schema change.
  Use the endpoint's default limit of 20. No paging, configurable limit,
  order-history fetch, new sorting, or additional performance target.
- **Tests**: Vitest/Testing Library and MSW for state/races; Playwright and
  the existing disposable full stack for shopping journeys. See [validation](quickstart.md).
- **Compatibility and rollback**: additive navigation/route only. Removing the
  entry and feature route restores the old storefront; no data rollback,
  contract migration or release action is needed for this design.

## Constitution Check

Reviewed before design and again against the [UI contract](contracts/storefront.md)
and [state model](data-model.md). **Pass at design level**, not a runtime or
security certification. Applied [engineering standards section 10](../../docs/engineering-standards.md)
as follows:

| Area | Application to F-012 |
|---|---|
| Contract and structure | Approved FRs below; consume generated response types and keep the new read inside the catalogue feature. No new controller, injected service, or entity boundary. |
| Persistence | No persistence, migrations, monetary arithmetic, associations, stock updates or database invariants change. Display existing formatted prices only. |
| Security | The authenticated GET derives ownership from the server session. No caller-supplied identity, credentials in code, private list persistence, or private-data logging. Preserve Problem Details and session expiry. Existing password policy, CORS, operational endpoints, order/payment state machines, locks and idempotency are unaffected. |
| Dependencies | Reuse installed pinned dependencies. No additions or version changes; no new dependency scan claimed. |
| Quality and evidence | Keyboard and session-isolation assertions, guest/401, error/retry, and home regression are required. No new server logic requiring slice/database tests; existing backend tests are evidence of design intent only. No new clock, suppressions or money model. Record actual runs and unrun checks separately. |
| Scope and approval | Brownfield baseline and alternatives in [research](research.md). Specification, design, tasks, and analysis were approved before implementation; implementation was separately authorized and accepted. Published in [PR #1](https://github.com/rav17/bookworm-bookstore/pull/1), merged to `main` by @rav17 on 2026-12-11 (`9530e4f`); no reviewer approval or comments were recorded. |

## Project Structure

### Documentation (this feature)

[Research and source guidance](research.md), [state model](data-model.md),
[storefront contract](contracts/storefront.md), and [verification guide](quickstart.md).
Task generation and its acceptance-verification table follow design approval.

### Source code and delivery order (proposed)

| Step | Boundary and approach | Acceptance |
|---|---|---|
| 1. Read the current member's list | Add the private read to [catalogApi](../../frontend/src/features/catalog/catalogApi.ts) with key `["member", memberId, "recommendations"]`, `meta.private`, the supplied signal and the shared response/error helper. No member ID sent. | FR-002/004; SC-001/002 |
| 2. Add the page and navigation | Lazy route `/recommendations` and member-only shell link. Use a session guard outside a member-keyed child, the existing [book grid](../../frontend/src/features/catalog/BookGrid.tsx), and the existing product detail links. Render neutral copy and distinct accessible states. | FR-001/003/004/005; SC-001/002/003 |
| 3. Prove behavior and preservation | Component tests in the catalogue feature and a focused browser journey in `frontend/e2e`. Compare ordered IDs, late results, back navigation, retry, keyboard interaction, public home, basket and orders per [quickstart](quickstart.md). Update storefront documentation and record actual results. | FR-001 to FR-006; SC-001 to SC-004 |

**Main risk**: a successful old response after sign-out or a new identity
must never restore titles. Test with distinct controlled lists, not just
two new accounts that might legitimately receive the same curated books.
No unresolved design dependencies or constitution exceptions.
