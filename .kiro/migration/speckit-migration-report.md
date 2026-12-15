# Spec Kit to Kiro Migration Report

## Summary

- Direction: Spec Kit to Kiro. Source: Spec Kit 1.0.7 (integration `copilot`, script `ps`). Active feature in `.specify/feature.json`: `specs/012-member-recommendations-ui`.
- Migration_Plan: accepted in full (all 12 Feature_Folders and the Constitution). The one uncommitted item at acceptance was untracked `docs/demo/`, outside the protected set.
- Kiro_Specs created: 12. Requirements: 45. Acceptance criteria: 433. Task items carried: 431 (431 complete, 0 incomplete).
- Steering files created: 1 (.kiro/steering/constitution.md, inclusion: always, body verbatim).
- Files merged: 0. Files skipped because a target already existed: 0. No hooks were created.
- Verification: 85 of 85 checks passed, 0 failed.

## Files Created

| Source | Target |
|---|---|
| .specify/memory/constitution.md | .kiro/steering/constitution.md |
| specs/001-platform-foundation/spec.md | .kiro/specs/platform-foundation/requirements.md |
| (generated, no source) | .kiro/specs/platform-foundation/.config.kiro |
| specs/001-platform-foundation/plan.md | .kiro/specs/platform-foundation/design.md |
| specs/001-platform-foundation/research.md | .kiro/specs/platform-foundation/design.md (section) |
| specs/001-platform-foundation/data-model.md | .kiro/specs/platform-foundation/design.md (section) |
| specs/001-platform-foundation/quickstart.md | .kiro/specs/platform-foundation/design.md (section) |
| specs/001-platform-foundation/contracts/openapi.yaml | .kiro/specs/platform-foundation/design.md (section) |
| specs/001-platform-foundation/checklists/requirements.md | .kiro/specs/platform-foundation/design.md (section) |
| specs/001-platform-foundation/tasks.md | .kiro/specs/platform-foundation/tasks.md |
| specs/002-member-access/spec.md | .kiro/specs/member-access/requirements.md |
| (generated, no source) | .kiro/specs/member-access/.config.kiro |
| specs/002-member-access/plan.md | .kiro/specs/member-access/design.md |
| specs/002-member-access/research.md | .kiro/specs/member-access/design.md (section) |
| specs/002-member-access/data-model.md | .kiro/specs/member-access/design.md (section) |
| specs/002-member-access/quickstart.md | .kiro/specs/member-access/design.md (section) |
| specs/002-member-access/contracts/openapi.yaml | .kiro/specs/member-access/design.md (section) |
| specs/002-member-access/checklists/requirements.md | .kiro/specs/member-access/design.md (section) |
| specs/002-member-access/tasks.md | .kiro/specs/member-access/tasks.md |
| specs/003-catalogue-discovery/spec.md | .kiro/specs/catalogue-discovery/requirements.md |
| (generated, no source) | .kiro/specs/catalogue-discovery/.config.kiro |
| specs/003-catalogue-discovery/plan.md | .kiro/specs/catalogue-discovery/design.md |
| specs/003-catalogue-discovery/research.md | .kiro/specs/catalogue-discovery/design.md (section) |
| specs/003-catalogue-discovery/data-model.md | .kiro/specs/catalogue-discovery/design.md (section) |
| specs/003-catalogue-discovery/quickstart.md | .kiro/specs/catalogue-discovery/design.md (section) |
| specs/003-catalogue-discovery/contracts/openapi.yaml | .kiro/specs/catalogue-discovery/design.md (section) |
| specs/003-catalogue-discovery/checklists/requirements.md | .kiro/specs/catalogue-discovery/design.md (section) |
| specs/003-catalogue-discovery/tasks.md | .kiro/specs/catalogue-discovery/tasks.md |
| specs/004-cart-pricing/spec.md | .kiro/specs/cart-pricing/requirements.md |
| (generated, no source) | .kiro/specs/cart-pricing/.config.kiro |
| specs/004-cart-pricing/plan.md | .kiro/specs/cart-pricing/design.md |
| specs/004-cart-pricing/research.md | .kiro/specs/cart-pricing/design.md (section) |
| specs/004-cart-pricing/data-model.md | .kiro/specs/cart-pricing/design.md (section) |
| specs/004-cart-pricing/quickstart.md | .kiro/specs/cart-pricing/design.md (section) |
| specs/004-cart-pricing/contracts/cart.openapi.yaml | .kiro/specs/cart-pricing/design.md (section) |
| specs/004-cart-pricing/checklists/requirements.md | .kiro/specs/cart-pricing/design.md (section) |
| specs/004-cart-pricing/tasks.md | .kiro/specs/cart-pricing/tasks.md |
| specs/005-orders/spec.md | .kiro/specs/orders/requirements.md |
| (generated, no source) | .kiro/specs/orders/.config.kiro |
| specs/005-orders/plan.md | .kiro/specs/orders/design.md |
| specs/005-orders/research.md | .kiro/specs/orders/design.md (section) |
| specs/005-orders/data-model.md | .kiro/specs/orders/design.md (section) |
| specs/005-orders/quickstart.md | .kiro/specs/orders/design.md (section) |
| specs/005-orders/contracts/orders.yaml | .kiro/specs/orders/design.md (section) |
| specs/005-orders/checklists/requirements.md | .kiro/specs/orders/design.md (section) |
| specs/005-orders/tasks.md | .kiro/specs/orders/tasks.md |
| specs/006-payments/spec.md | .kiro/specs/payments/requirements.md |
| (generated, no source) | .kiro/specs/payments/.config.kiro |
| specs/006-payments/plan.md | .kiro/specs/payments/design.md |
| specs/006-payments/research.md | .kiro/specs/payments/design.md (section) |
| specs/006-payments/data-model.md | .kiro/specs/payments/design.md (section) |
| specs/006-payments/quickstart.md | .kiro/specs/payments/design.md (section) |
| specs/006-payments/contracts/payments.yaml | .kiro/specs/payments/design.md (section) |
| specs/006-payments/checklists/requirements.md | .kiro/specs/payments/design.md (section) |
| specs/006-payments/tasks.md | .kiro/specs/payments/tasks.md |
| specs/007-cancel-return-shipping/spec.md | .kiro/specs/cancel-return-shipping/requirements.md |
| (generated, no source) | .kiro/specs/cancel-return-shipping/.config.kiro |
| specs/007-cancel-return-shipping/plan.md | .kiro/specs/cancel-return-shipping/design.md |
| specs/007-cancel-return-shipping/research.md | .kiro/specs/cancel-return-shipping/design.md (section) |
| specs/007-cancel-return-shipping/data-model.md | .kiro/specs/cancel-return-shipping/design.md (section) |
| specs/007-cancel-return-shipping/quickstart.md | .kiro/specs/cancel-return-shipping/design.md (section) |
| specs/007-cancel-return-shipping/contracts/openapi-delta.yaml | .kiro/specs/cancel-return-shipping/design.md (section) |
| specs/007-cancel-return-shipping/checklists/requirements.md | .kiro/specs/cancel-return-shipping/design.md (section) |
| specs/007-cancel-return-shipping/tasks.md | .kiro/specs/cancel-return-shipping/tasks.md |
| specs/008-personalisation-engagement/spec.md | .kiro/specs/personalisation-engagement/requirements.md |
| (generated, no source) | .kiro/specs/personalisation-engagement/.config.kiro |
| specs/008-personalisation-engagement/plan.md | .kiro/specs/personalisation-engagement/design.md |
| specs/008-personalisation-engagement/research.md | .kiro/specs/personalisation-engagement/design.md (section) |
| specs/008-personalisation-engagement/data-model.md | .kiro/specs/personalisation-engagement/design.md (section) |
| specs/008-personalisation-engagement/quickstart.md | .kiro/specs/personalisation-engagement/design.md (section) |
| specs/008-personalisation-engagement/contracts/engagement.yaml | .kiro/specs/personalisation-engagement/design.md (section) |
| specs/008-personalisation-engagement/checklists/requirements.md | .kiro/specs/personalisation-engagement/design.md (section) |
| specs/008-personalisation-engagement/tasks.md | .kiro/specs/personalisation-engagement/tasks.md |
| specs/009-frontend-shopping/spec.md | .kiro/specs/frontend-shopping/requirements.md |
| (generated, no source) | .kiro/specs/frontend-shopping/.config.kiro |
| specs/009-frontend-shopping/plan.md | .kiro/specs/frontend-shopping/design.md |
| specs/009-frontend-shopping/research.md | .kiro/specs/frontend-shopping/design.md (section) |
| specs/009-frontend-shopping/data-model.md | .kiro/specs/frontend-shopping/design.md (section) |
| specs/009-frontend-shopping/quickstart.md | .kiro/specs/frontend-shopping/design.md (section) |
| specs/009-frontend-shopping/contracts/customer-journey.md | .kiro/specs/frontend-shopping/design.md (section) |
| specs/009-frontend-shopping/checklists/requirements.md | .kiro/specs/frontend-shopping/design.md (section) |
| specs/009-frontend-shopping/tasks.md | .kiro/specs/frontend-shopping/tasks.md |
| specs/010-delivery-evidence/spec.md | .kiro/specs/delivery-evidence/requirements.md |
| (generated, no source) | .kiro/specs/delivery-evidence/.config.kiro |
| specs/010-delivery-evidence/plan.md | .kiro/specs/delivery-evidence/design.md |
| specs/010-delivery-evidence/research.md | .kiro/specs/delivery-evidence/design.md (section) |
| specs/010-delivery-evidence/data-model.md | .kiro/specs/delivery-evidence/design.md (section) |
| specs/010-delivery-evidence/quickstart.md | .kiro/specs/delivery-evidence/design.md (section) |
| specs/010-delivery-evidence/contracts/api-operation-coverage.md | .kiro/specs/delivery-evidence/design.md (section) |
| specs/010-delivery-evidence/checklists/requirements.md | .kiro/specs/delivery-evidence/design.md (section) |
| specs/010-delivery-evidence/tasks.md | .kiro/specs/delivery-evidence/tasks.md |
| specs/011-customer-order-lifecycle-ui/spec.md | .kiro/specs/customer-order-lifecycle-ui/requirements.md |
| (generated, no source) | .kiro/specs/customer-order-lifecycle-ui/.config.kiro |
| specs/011-customer-order-lifecycle-ui/plan.md | .kiro/specs/customer-order-lifecycle-ui/design.md |
| specs/011-customer-order-lifecycle-ui/research.md | .kiro/specs/customer-order-lifecycle-ui/design.md (section) |
| specs/011-customer-order-lifecycle-ui/data-model.md | .kiro/specs/customer-order-lifecycle-ui/design.md (section) |
| specs/011-customer-order-lifecycle-ui/quickstart.md | .kiro/specs/customer-order-lifecycle-ui/design.md (section) |
| specs/011-customer-order-lifecycle-ui/contracts/customer-ui.md | .kiro/specs/customer-order-lifecycle-ui/design.md (section) |
| specs/011-customer-order-lifecycle-ui/checklists/requirements.md | .kiro/specs/customer-order-lifecycle-ui/design.md (section) |
| specs/011-customer-order-lifecycle-ui/tasks.md | .kiro/specs/customer-order-lifecycle-ui/tasks.md |
| specs/012-member-recommendations-ui/spec.md | .kiro/specs/member-recommendations-ui/requirements.md |
| (generated, no source) | .kiro/specs/member-recommendations-ui/.config.kiro |
| specs/012-member-recommendations-ui/plan.md | .kiro/specs/member-recommendations-ui/design.md |
| specs/012-member-recommendations-ui/research.md | .kiro/specs/member-recommendations-ui/design.md (section) |
| specs/012-member-recommendations-ui/data-model.md | .kiro/specs/member-recommendations-ui/design.md (section) |
| specs/012-member-recommendations-ui/quickstart.md | .kiro/specs/member-recommendations-ui/design.md (section) |
| specs/012-member-recommendations-ui/contracts/storefront.md | .kiro/specs/member-recommendations-ui/design.md (section) |
| specs/012-member-recommendations-ui/checklists/requirements.md | .kiro/specs/member-recommendations-ui/design.md (section) |
| specs/012-member-recommendations-ui/tasks.md | .kiro/specs/member-recommendations-ui/tasks.md |
| (this run) | .kiro/migration/speckit-migration-report.md |

## Files Merged

None.

## Files Skipped

None. No target existed before this run, so no overwrite, merge or skip choice arose.

## Not Migrated

### Spec Kit templates (Kiro does not use them)

- `.specify/templates/architecture-diagrams/workflow.md`
- `.specify/templates/checklist-template.md`
- `.specify/templates/constitution-template.md`
- `.specify/templates/plan-template.md`
- `.specify/templates/spec-template.md`
- `.specify/templates/tasks-template.md`

### Spec Kit scripts and other `.specify` content

- `.specify/scripts/powershell/check-prerequisites.ps1` (script)
- `.specify/scripts/powershell/common.ps1` (script)
- `.specify/scripts/powershell/create-new-feature.ps1` (script)
- `.specify/scripts/powershell/resolve-template.ps1` (script)
- `.specify/scripts/powershell/setup-plan.ps1` (script)
- `.specify/scripts/powershell/setup-tasks.ps1` (script)
- `.specify/.gitignore`
- `.specify/bugs/cart-csrf-status/assessment.md`
- `.specify/bugs/cart-csrf-status/fix.md`
- `.specify/bugs/cart-csrf-status/test.md`
- `.specify/bugs/coupon-contract-request/assessment.md`
- `.specify/bugs/coupon-contract-request/fix.md`
- `.specify/bugs/coupon-contract-request/test.md`
- `.specify/bugs/login-invalid-password-test/assessment.md`
- `.specify/bugs/login-invalid-password-test/fix.md`
- `.specify/bugs/login-invalid-password-test/test.md`
- `.specify/bugs/postgres-timezone-startup/assessment.md`
- `.specify/bugs/postgres-timezone-startup/fix.md`
- `.specify/bugs/postgres-timezone-startup/test.md`
- `.specify/bugs/stale-basket-count/assessment.md`
- `.specify/bugs/stale-basket-count/fix.md`
- `.specify/bugs/stale-basket-count/test.md`
- `.specify/bugs/testcontainers-podman-connection/assessment.md`
- `.specify/bugs/testcontainers-podman-connection/fix.md`
- `.specify/bugs/testcontainers-podman-connection/test.md`
- `.specify/extensions.yml`
- `.specify/extensions/.registry`
- `.specify/extensions/bug/commands/speckit.bug.assess.md`
- `.specify/extensions/bug/commands/speckit.bug.fix.md`
- `.specify/extensions/bug/commands/speckit.bug.test.md`
- `.specify/extensions/bug/extension.yml`
- `.specify/extensions/bug/README.md`
- `.specify/feature.json`
- `.specify/init-options.json`
- `.specify/integration.json`
- `.specify/integrations/claude.manifest.json`
- `.specify/integrations/copilot.manifest.json`
- `.specify/integrations/speckit.manifest.json`
- `.specify/workflows/speckit/workflow.yml`
- `.specify/workflows/workflow-registry.json`

`.specify/feature.json` and `.specify/init-options.json` were read for the active-feature marker and the version check only.

### Spec Kit files with no Kiro target

- `specs/010-delivery-evidence/ai-test-review.md`
- `specs/010-delivery-evidence/endpoint-results.md`
- `specs/010-delivery-evidence/security-review.md`
- `specs/010-delivery-evidence/verification-report.md`
- `specs/001-platform-foundation/spikes.md`

Links in the generated files that pointed to `endpoint-results.md`, `verification-report.md` and similar files were rewritten to point back to `specs/<folder>/`.

### Contracts referenced by path only (more than 200 lines)

- `specs/001-platform-foundation/contracts/openapi.yaml` (217 lines)
- `specs/002-member-access/contracts/openapi.yaml` (714 lines)
- `specs/003-catalogue-discovery/contracts/openapi.yaml` (483 lines)
- `specs/004-cart-pricing/contracts/cart.openapi.yaml` (384 lines)
- `specs/005-orders/contracts/orders.yaml` (449 lines)
- `specs/007-cancel-return-shipping/contracts/openapi-delta.yaml` (495 lines)
- `specs/008-personalisation-engagement/contracts/engagement.yaml` (482 lines)

Contracts included in full: `006-payments/contracts/payments.yaml` (143 lines), `009-frontend-shopping/contracts/customer-journey.md`, `010-delivery-evidence/contracts/api-operation-coverage.md`, `011-customer-order-lifecycle-ui/contracts/customer-ui.md`, `012-member-recommendations-ui/contracts/storefront.md`.

### Sections of `tasks.md` not carried (Task Conversion rules carry only phases, sub-headings, Goal, Independent Test, Checkpoint and task items)

- All 12 features: Dependencies and Execution Order, Implementation Strategy, Verification table (also named Verification Matrix, Verification Traceability, Acceptance Verification Table, Acceptance-Criterion Verification Plan, FR coverage matrix, Final Acceptance Record, Review Gate), and Notes where present.
- Also not carried: Parallel Example sections (003, 005, 007, 008, 010, 011); Format sections (002, 004, 005, 006, 008) and `008` Path Conventions; `001` Spike protocol, Review notes for the tasks gate, Task counts and FR coverage matrix; `007` Verification Traceability; `011` Implementation record; phase prose such as Purpose and "No setup tasks."; and the header paragraphs (Input, Tests, Organization).
- The prose under `###` sub-headings of convergence phases (for example `011` Phase 7) is not carried; only the headings are.

## Open Questions

Spec Kit clarification markers (`[NEEDS CLARIFICATION: ...]`):

- None found in any `spec.md`.

Edge cases and success criteria that state a condition without a stated outcome were not invented into criteria. Each is listed here:

- `012-member-recommendations-ui`: "Switching accounts need not produce different titles" is test guidance, not an outcome.
- `011-customer-order-lifecycle-ui`: a return with both physical and digital lines, a partial quantity, an invalid reason, or quantities already committed to another return has no stated outcome.
- `008-personalisation-engagement`: no completed orders or no eligible recommendations; all eligible recommendations unavailable; duplicate review or repeated save/follow; member already has a current review; book or writer removed after being saved (partly covered by FR-011); member loses access or signs out; review missing content or over the limit (covered by scenario 3.2).
- `007-cancel-return-shipping`: return asks for more units than purchased or only some lines; delivery unavailable or postal data invalid; estimate changes between quote and order; digital-only, mixed or no deliverable items; concurrent cancellation or return with different idempotency keys (covered by SC-002).
- `006-payments`: payment request omits a token, names an unsupported method, supplies raw card data, reuses a reference with a changed order or method, or includes a client amount; decline followed by retry, unknown outcome retried, or duplicate success notifications; race at the 15-minute cutoff; refund for an uncaptured payment, over the remaining amount, repeated, or with an unknown or failed provider result; secrets in logs or errors (covered by FR-004 and FR-012).
- `003-catalogue-discovery`: all ten edge cases (empty category or publisher, no search matches, inverted price range, page beyond the result set, multi-format prices, missing optional values, no stock, unknown category/publisher/book, empty home sections, no session). Most restate scenarios 4.2, 2.4, 3.4 and 5.4 or FR-005 and FR-011.
- `002-member-access`: duplicate username differing in case; missing, short or long password; unknown username or wrong password; malformed or shared email; repeated sign-in attempts; sign-in with another session active or a pre-authentication session id; reused signed-out or expired session; missing or invalid CSRF token; anonymous request for a private resource; incomplete or invalid address; guessed address identifier; customer attempting to set a role. Most are covered by FR-001, FR-003, FR-005, FR-010, FR-011 and FR-012. Only the password-whitespace case became a criterion.
- `009-frontend-shopping`: empty sections, no matches, invalid filters and lost access; address edits, changed terms and stale checkout; double-clicks, Back/Forward, refresh and response loss; no eligible points or coupon, zero-payable, digital-only and expired pending order; keyboard-only use, narrow screens and long text.
- `004-cart-pricing`, `005-orders`, `010-delivery-evidence` and `001-platform-foundation`: every edge case became a criterion.

## Unmapped Items

### Story map (user story to Kiro requirement)

- `001`: US1 to Requirement 1, US2 to 2, US3 to 3, US4 to 4, US5 to 5, US6 to 6.
- `002`, `005`, `006`, `007`, `010`, `011`: US1 to 1, US2 to 2, US3 to 3.
- `003`: US1 to 1 through US5 to 5. `008`: US1 to 1 through US4 to 4. `004`: US1 to 1 through US4 to 4.
- `009`: US1 to 1 through US5 to 5, plus an added Requirement 6.
- `012`: US1 to Requirement 1, US2 to Requirement 2.

### Synthesized story lines

Spec Kit user stories are free prose, so every `**User Story:**` line in `requirements.md` is written by the migration (45 lines: 44 for the Spec Kit stories plus 1 for the added Requirement 6 in `009`). Roles used include "signed-in shopper", "member", "visitor", "project owner", "developer" and "client of the catalogue API". Review them.

### Unassigned functional requirements and success criteria

- `009-frontend-shopping`: FR-016, FR-017, FR-019 and SC-002, SC-005, SC-006 apply to every story. They sit under Requirement 6, "Unassigned Functional Requirements". FR-018 was placed under Requirement 2.
- No other feature had an unassigned FR.

### Sections kept verbatim under "Unmapped Content"

In `requirements.md`:

- `001`: Clarifications. `002`: Scope Boundaries, Source References. `003`: Approved F-003 Category Names. `007`: Clarifications. `008`: Clarifications, Source References. `009`: Scope and Review Boundary. `011`: Scope and Review Boundary.

In `design.md`, `plan.md` sections with no matching design section:

- `001`: Plan changes recorded after task generation
- `002`: Design Decisions; Implementation Sequence; Open Operational Risks (not blockers to this design)
- `003`: Design Decisions; Implementation Sequence; Open Risks (not blockers to this design)
- `004`: Design Decisions and Boundaries; Phase 0: Research; Phase 1: Design and Contracts
- `005`: Architecture and Design Decisions
- `006`: Architecture and Design Decisions; Migration, Compatibility, and Rollback
- `007`: Design Decisions; Architecture and Project Structure; Transaction and State Design; API Contract Plan; Risks and Follow-up
- `008`: Design Decisions; Public API Design; Open Risks and Decisions for Review
- `009`: Architecture and Design
- `010`: Design and Architecture
- `011`: Design and Integration

### Headings mapped by meaning

| Original heading (plan.md) | Mapped to (design.md) | Feature |
|---|---|---|
| Summary | Overview | all 12 |
| Verification Strategy | Testing Strategy | 011 |
| Verification Strategy and Traceability | Testing Strategy | 009 |
| Verification Plan | Testing Strategy | 005, 006, 007, 008 |
| Constitution Check (post-design) | kept under its own heading | 011 |

The plan header lines (Branch, Date, Input, Status) were placed under Overview. Headings of embedded files were demoted so they nest under their design section.

### Link rewrites

`.kiro/specs/<name>/` is one directory deeper than `specs/<folder>/`. Root-relative links gained an extra `../`, links to other features now point to `specs/<folder>/`, and links between a feature's own files now point to `requirements.md`, `design.md` or a `design.md` section anchor.

## Command Mapping

| Spec Kit command | Kiro equivalent | Mechanism |
|---|---|---|
| constitution | `.kiro/steering/constitution.md` | steering |
| specify | Requirements phase of a Kiro spec | Kiro spec workflow |
| clarify | Requirements refinement in the Kiro spec | Kiro spec workflow |
| plan | Design phase of a Kiro spec | Kiro spec workflow |
| tasks | Tasks phase of a Kiro spec | Kiro spec workflow |
| analyze | Read-only cross-document consistency check hook | hook |
| implement | Running tasks from the Kiro spec's tasks.md | Kiro spec workflow |
| checklist | Requirements review of the Kiro spec | Kiro spec workflow |
| converge | Post-task verification hook | hook |

Files found (skills layout, `.github/skills/`). The mapping is a recommendation. No hook was created.

- `.github/skills/speckit-analyze/SKILL.md`: analyze, hook
- `.github/skills/speckit-checklist/SKILL.md`: checklist, Kiro spec workflow
- `.github/skills/speckit-clarify/SKILL.md`: clarify, Kiro spec workflow
- `.github/skills/speckit-constitution/SKILL.md`: constitution, steering
- `.github/skills/speckit-converge/SKILL.md`: converge, hook
- `.github/skills/speckit-implement/SKILL.md`: implement, Kiro spec workflow
- `.github/skills/speckit-plan/SKILL.md`: plan, Kiro spec workflow
- `.github/skills/speckit-specify/SKILL.md`: specify, Kiro spec workflow
- `.github/skills/speckit-tasks/SKILL.md`: tasks, Kiro spec workflow

No files were found in `.github/prompts/` or `.claude/commands/`.

## Manual Decision Required

These command files are classified `other`. They are unmodified and have no hook.

- `.github/skills/speckit-bug-assess/SKILL.md`: assesses a bug report (pasted text or URL) against the codebase and produces an assessment with possible remediation. Extension `bug`.
- `.github/skills/speckit-bug-fix/SKILL.md`: applies the remediation from a bug assessment and records what was changed. Extension `bug`.
- `.github/skills/speckit-bug-test/SKILL.md`: validates that a previously fixed bug is resolved and records the verification report. Extension `bug`.
- `.github/skills/speckit-taskstoissues/SKILL.md`: converts existing tasks into dependency-ordered GitHub issues from the design artifacts.

Spec Kit commands run on demand and Kiro hooks are event-driven. If you want hooks for any of these, tell me which files and which trigger to use.

## Verification

Per Kiro_Spec checks: requirements.md, .config.kiro, design.md, tasks.md, task item count, completed item count, encoding. Checks run: 85. Passed: 85. Failed: 0. (The re-hash counts as one check.)

| Kiro_Spec | requirements.md | .config.kiro | design.md | tasks.md | task count | completed count | encoding |
|---|---|---|---|---|---|---|---|
| `platform-foundation` | pass | pass | pass | pass | pass | pass | pass |
| `member-access` | pass | pass | pass | pass | pass | pass | pass |
| `catalogue-discovery` | pass | pass | pass | pass | pass | pass | pass |
| `cart-pricing` | pass | pass | pass | pass | pass | pass | pass |
| `orders` | pass | pass | pass | pass | pass | pass | pass |
| `payments` | pass | pass | pass | pass | pass | pass | pass |
| `cancel-return-shipping` | pass | pass | pass | pass | pass | pass | pass |
| `personalisation-engagement` | pass | pass | pass | pass | pass | pass | pass |
| `frontend-shopping` | pass | pass | pass | pass | pass | pass | pass |
| `delivery-evidence` | pass | pass | pass | pass | pass | pass | pass |
| `customer-order-lifecycle-ui` | pass | pass | pass | pass | pass | pass | pass |
| `member-recommendations-ui` | pass | pass | pass | pass | pass | pass | pass |

Re-hash of protected files (SHA-256, everything under `.specify/` and `specs/` plus the 13 `speckit-*` skill folders): 162 files compared; changed 0, removed 0, added 0. Result: pass.

Checks not run: no Kiro IDE spec-workflow load test; no link checker beyond relative-file existence; EARS wording was not machine-validated.

## Manual Follow-ups

1. Review each `requirements.md` in Kiro, especially the synthesized `**User Story:**` lines and the EARS rewrites of Given/When/Then scenarios.
2. Broken relative links remain in these generated `tasks.md` files, because task text must stay unchanged: `001` (`./quickstart.md`, `./spec.md`, `../../docs/runbook.md`, `../../docs/solution-plan.md`, `./research.md#...`, `./plan.md#...`), `002` (`./data-model.md`, `./plan.md#constitution-check`), `009` (`./quickstart.md#current-validation-status`), `010` (`./contracts/api-operation-coverage.md`, `./verification-report.md`).
3. The acceptance verification tables and evidence records in the source `tasks.md` files were not carried. Keep using `specs/<folder>/tasks.md` for them or copy the ones you need.
4. `005` Requirement 2 refers to "this requirement's fourth criterion" where the source said "US2". Check the wording.
5. `.kiro/specs/<name>/tasks.md` files are all marked complete, matching the source. Re-open any you want Kiro to run again.
6. Source removal was not requested. `.specify/`, `specs/` and the `speckit-*` skills are unchanged.
7. Optional: choose hooks for the four `other` commands and for `analyze` and `converge`.

