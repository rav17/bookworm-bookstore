# Implementation Plan: Customer Order Lifecycle UI

**Branch**: `main` (no feature branch created) | **Date**: 2026-12-10 | **Spec**: [spec.md](./spec.md)

**Input**: Approved-for-planning specification from
`specs/011-customer-order-lifecycle-ui/spec.md`.

## Summary

Extend the existing signed-in order history and detail journey with customer
cancellation, return-request, shipment, and refund progress. Reuse the
existing typed OpenAPI client, owner-scoped order queries, member-scoped
recovery store, shared error/session handling, and F-007 customer endpoints.
The service remains authoritative for eligibility and all lifecycle/financial
outcomes; no backend, OpenAPI, schema, production staff, or carrier changes
are planned.

## Technical Context

**Language/Version**: TypeScript 5.9.3, React 19.3.1
**Primary Dependencies**: Vite 8.4.2, TanStack Query 5.108.7,
`openapi-fetch` 0.17.0, React Router 8.5.3; use existing dependencies only.
**Storage**: Existing PostgreSQL-backed F-007 service is the source of truth.
Persist only member-scoped request-recovery intent in the existing validated
browser recovery store; no database or schema change.
**Testing**: Vitest, Testing Library, MSW, Playwright, axe-core, existing
isolated PostgreSQL 18 E2E harness.
**Target Platform**: Existing responsive web storefront in supported modern
browsers.
**Project Type**: Brownfield full-stack application; this increment changes
the React/TypeScript frontend and its test fixtures only.
**Performance Goals**: No new numeric target; preserve existing order-page
loading behavior and do not add background polling.
**Constraints**: Reuse `/orders` and `/orders/:orderId`; use only existing
owner-authenticated F-007 APIs; preserve session/CSRF protections and
immutable purchase snapshots; no new production routes, dependencies, staff
screens, carrier integration, or deployment work. Do not calculate service
eligibility, refund values, points, or delivery estimates in the browser.

## Constitution Check

*Gate before Phase 0: PASS. Re-check after Phase 1 below.*

Constitution Principle V is met: the bounded specification was approved
before planning. The user subsequently approved this plan, revised
tasks/analysis, and implementation in sequence. Finished-code acceptance and
publication are not implied by those authorizations.

The Constitution's required AI-codegen checklist in
`docs/engineering-standards.md` section 10 is applied:

| Checklist area | Plan result |
|---|---|
| Requirement traceability | PASS: customer behaviors map to FR-001–FR-012 and SC-001–SC-006 in the approved spec. |
| Contract-first/API structure | N/A for contract changes: F-007 already defines the required operations and generated TypeScript types. No contract or controller changes are planned. |
| Package/module boundaries | PASS: keep UI and query logic under `frontend/src/features/orders`; use shared API and recovery helpers, with no backend entity/repository access. |
| Persistence/migrations | N/A: no server persistence or schema changes. |
| Security/authorization | PASS: use authenticated owner-scoped APIs, existing CSRF/session handling, member-scoped private query keys, and no operational controls. Never infer ownership or eligibility from client input. |
| Money and business rules | PASS: render service-supplied values only; no client-supplied totals, role, owner, or status, and no client eligibility/refund calculations. |
| Idempotency and state transitions | PASS: persist a bounded intent before POST, use the same key and payload on retry, reconcile with owner reads, and keep the service state machine authoritative. |
| Secrets and sensitive data | PASS with browser-storage limitation recorded: persist no credentials, response body, address, payment data, or CSRF value; clear member operations on session end. |
| Error handling | PASS: preserve shared Problem Details/error presentation; rejected and uncertain outcomes must not produce success-shaped fallbacks. |
| Verification | PASS for plan: baseline focused order tests and typecheck passed before specification drafting; implementation tests are specified below and in `quickstart.md`. |
| Backend-only quality checks | N/A: no backend code changes; retain F-007 backend contract/security tests as existing coverage rather than changing them. |

No constitution deviation or new dependency is required.

## Design and Integration

1. **Order detail remains the entry point.** Keep the existing guest sign-in prompt and return link,
   owner-scoped `useMemberOrder`, the immutable order/address/price snapshot,
   `StatusHistory`, approximate estimate disclaimer, pending-payment recovery,
   and Buy Again behavior. Add customer lifecycle panels only where the
   service-returned order state and lines make those panels relevant.
2. **Use typed owner-scoped reads.** Add query options for cancellation and
   return progress under member/order query keys and `meta: { private: true }`.
   Cancellation `404` is interpreted as no cancellation only after the
   existing owner-scoped order read succeeds; other failures use the shared
   error path. Returns use the existing page response, including an empty
   `items` array.
3. **Use a deliberate review step.** Cancellation requires a separate
   confirmation action. Return selection is reviewed before submission and
   includes the selected supported reason and physical line quantities.
   Use semantic headings, labels, fieldsets, inline validation, and status or
   alert regions consistent with existing form patterns. Do not add a modal
   library.
4. **Preserve exactly-once user intent across uncertainty.** Extend
   `RecoveryOperation` with bounded cancellation and return variants. Save
   before POST; cancellation retains its key/order ID, and return additionally
   retains its enum reason and selected `{ bookFormatId, quantity }` lines.
   On uncertain outcomes, first re-read lifecycle state. If not found yet,
   allow retry only with the same stored key and unchanged payload. Keep the
   intent when the reconciliation read fails. Remove it only after a
   definitive accepted or rejected outcome has been reconciled. Use the
   existing session-end cleanup and unknown-field validation.
5. **Keep cache and presentation server-backed.** Do not optimistically
   change status or financial data. After successful writes, await invalidation
   of the member's order query prefix so history, order detail, and lifecycle
   panels re-read authoritative state. Do not add automatic polling; page
   entry/refocus and an explicit refresh affordance are sufficient for later
   progress review. The implementation uses an explicit "Refresh order
   progress" control scoped to the member/order query prefix; the shared
   refocus-refresh setting remains disabled. A failed refresh retains
   snapshots and draft state unless the order is no longer accessible.
   Mutation callbacks may update only the original private query while its
   owning session remains current; late results after cleanup are ignored.
6. **Keep staff operations outside the product UI.** The Playwright setup may
   register a dedicated disposable test account, grant it the existing
   `ADMIN` role only in the run-owned E2E database, and call F-007 operations
   APIs to establish shipped/delivered/accepted test states. It must validate
   the generated `bw-e2e-<runId>` container identity and must not add
   production account provisioning or expose staff controls to customers.

## Verification Strategy

- **Unit/component (Vitest + Testing Library + MSW)**: confirmation and
  review steps; supported reasons and physical whole-number quantity limits;
  no action for non-applicable status/digital-only line; accessible validation
  and error/status announcements; separate order, shipment, return, and refund
  states; missing values shown as unavailable rather than zero.
- **Recovery tests**: accepted shape/version, same key and identical payload
  only, member isolation, malformed/unknown field rejection, removal on
  session end, and storage failure surfaced to the user.
- **API/query tests**: owner-scoped member/order keys, private query metadata,
  expected cancellation absence versus real API errors, successful writes
  invalidating the relevant order prefix, no optimistic or automatic
  duplicate write.
- **Integrated browser tests**: confirmed, shipped, delivered, digital-only,
  and ineligible order scenarios in the disposable PostgreSQL harness;
  successful and rejected actions; lost-response/reload reconciliation;
  partial physical return; distinct shipment/refund states; unauthenticated
  and non-owner privacy; accessible keyboard flows and axe checks.
- **Regression**: existing order-history/detail, payment recovery, Buy Again,
  session privacy, frontend typecheck, lint, and production build must remain
  green. Do not alter unrelated F-009 work or the separately tracked basket
  count observation.

## Project Structure

### Documentation (this feature)

```text
specs/011-customer-order-lifecycle-ui/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── customer-ui.md
├── checklists/
│   └── requirements.md
└── tasks.md                 # Approved tasks and actual verification evidence
```

### Source Code (repository root)

```text
frontend/
├── src/
│   ├── features/orders/
│   │   ├── OrderDetailPage.tsx           # Existing page; mount lifecycle panels
│   │   ├── OrderLifecyclePanel.tsx        # Customer actions and progress
│   │   ├── orderLifecycleApi.ts           # Typed F-007 query/mutation integration
│   │   ├── orderLifecycle.test.tsx        # Focused customer UI behavior tests
│   │   ├── orderLifecycleApi.test.tsx     # Typed-query/mutation tests
│   │   ├── statusLabels.ts                # Shared customer state labels
│   │   └── statusLabels.test.ts           # Label coverage
│   └── shared/api/
│       ├── recovery.ts                    # Add minimal typed action intents
│       └── recovery.test.ts               # Validate/persist/remove action intents
└── e2e/
    ├── order-lifecycle.spec.ts            # Integrated customer journeys
    ├── fixtures.ts                        # Dedicated run-owned operations identity
    └── environment.ps1                    # Only if safe fixture setup needs extension
```

**Structure Decision**: Keep this as a frontend feature under the existing
orders package and share existing session, API, recovery, and test harness
infrastructure. The source tree reflects the implemented frontend files.
Backend structure and OpenAPI contracts remain unchanged.

## Constitution Check (post-design)

**PASS.** Phase 1 preserves the pre-design results. All server-side rules,
authorization, contract and migration checklist items are correctly retained
or marked N/A for a frontend-only increment. The design adds no external
dependency, staff product surface, optimistic state, or unapproved
specification scope. The known E2E-fixture isolation boundary and the
asynchronous nature of refund progress are explicitly included in the design
and verification criteria.

**Plan gate**: Completed before task generation. The user approved revised
tasks/analysis and implementation before source work began. Convergence
corrections restore this approved scope; they do not authorize backend
changes, deployment, publication, or diagram updates.

## Complexity Tracking

No constitution violations; no additional abstraction or dependency proposed.
