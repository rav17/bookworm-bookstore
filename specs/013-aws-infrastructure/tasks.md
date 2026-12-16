# Tasks: AWS Infrastructure Foundation

**Input**: [spec.md](./spec.md), [plan.md](./plan.md)
**Status**: Draft. The user asked for the CDK code on 2026-12-15, so the local code and tests exist (see [evidence](./evidence/implementation-evidence.md)). T000 is **not** met: the specification, plan and tasks are not yet approved and the three clarifications are open (see [approvals](./evidence/approvals.md)). Nothing is deployed. Every GATE task below remains blocked.
**Tests**: Included. The specification requires verified outcomes (SC-001 to SC-008).

## Format

`[ID] [P?] [Story] Description (requirements) | Verification`

- **[P]**: can run in parallel (different files, no dependency).
- Tasks marked **GATE** need the user's explicit approval before they start. Deployment tasks are always gated.
- Every task records its commands and results in `specs/013-aws-infrastructure/evidence/` (FR-016). A check that was not run is listed as not run.

## Phase 0: Pre-implementation gates

- [ ] T000 **GATE** Specification approved, the three `[NEEDS CLARIFICATION]` items answered (account structure, RPO/RTO, DR Region), plan reviewed, and these tasks analyzed. (FR-003, FR-008, FR-014) | Written approval recorded in `evidence/approvals.md`.

## Phase 1: Setup

- [x] T001 Create `infra/` with `cdk.json`, `requirements.txt`, `requirements-dev.txt`. Pin `aws-cdk-lib`, `constructs`, `cdk-nag`, `pytest`, `pip-audit`. Record the CDK CLI version and library compatibility and the chosen Python version. (FR-001) | `pip install -r` succeeds in a clean virtual environment. Versions recorded. **Done (local): Pinned in infra/requirements*.txt and infra/package.json. CLI 2.1142.0 was too old, so CLI 2.1151.0 is pinned.**
- [ ] T002 Record the baseline: run the existing backend and frontend test commands and note results and any pre-existing failures. (Principle II) | Output in `evidence/baseline.md`.
- [x] T003 [P] Add `infra/.gitignore` (`cdk.out`, virtual environment, caches) and confirm no credentials or account ids are committed. (FR-015) | `git status` shows only intended files. **Done (local): infra/.gitignore added. Secret and key scan found no credentials or account ids.**
- [ ] T004 [P] Add a CI workflow that installs the pinned dependencies, then runs `cdk synth`, `pytest`, and `pip-audit` with no AWS credentials. (FR-001, SC-001) | Workflow run recorded. Fails if any credential variable is set. **Partly done: Workflow written at .github/workflows/infra.yml. NOT run on GitHub. Actions are not pinned to SHAs.**

## Phase 2: Foundational (blocks all stories)

- [x] T005 Write `bookworm_infra/config.py` with environment selection from context. No account id in source. Supply the Availability Zone list through context so synthesis needs no AWS call. (FR-001, FR-003) | Test: synth succeeds with an empty environment. **Done (local): bookworm_infra/config.py. Synthesis needs no environment (test_config.py).**
- [x] T006 [P] Write `tags.py` as a CDK Aspect applying environment, feature, and owner tags. (FR-005) | Test (`test_baseline.py`): every taggable resource has all three tags (SC-003). **Done (local): bookworm_infra/tags.py. test_baseline.py tag tests pass.**
- [x] T007 [P] Write `nag.py` applying the `cdk-nag` AWS Solutions pack, with a suppression helper that rejects an empty reason. (FR-002) | Test (`test_nag.py`): empty reason fails. Valid reason passes. **Done (local): bookworm_infra/nag.py. test_nag.py passes.**

**Checkpoint**: an empty app synthesizes in CI with no credentials and the tag and nag checks are active.

## Phase 3: User Story 1, reviewable and policy-checked infrastructure (P1, MVP)

**Goal**: changes are previewable and rule violations fail the build.
**Independent test**: introduce a deliberate violation and watch CI fail.

- [x] T008 [US1] Add `test_nag.py` deliberate-violation case: a throwaway stack with a public database must produce a failing finding. Keep it as a negative test that asserts the failure. (FR-002, SC-002) | Test passes by asserting the finding exists. **Done (local): test_nag.py deliberate-violation case passes.**
- [ ] T009 [US1] Document how to produce and read the change preview (`cdk diff`), and how a replacement of a stateful resource appears. (FR-012) | Section in `infra/README.md`. A sample diff recorded in `evidence/`. **Partly done: infra/README.md written. A sample cdk diff was NOT produced (needs a deployed stack).**
- [x] T010 [US1] Run the full check suite and record the result. (SC-001) | `evidence/us1-checks.md` with commands and output. **Done (local): See evidence/implementation-evidence.md. 50 tests passed.**

## Phase 4: User Story 2, secure and auditable baseline (P1)

**Goal**: keys, logs, budgets and detection exist before any data store.
**Independent test**: a test API call appears in the audit trail. A test budget notification arrives.

- [x] T011 [US2] Write `baseline_stack.py` KMS keys (database, secrets, logs, object storage, container images) with rotation enabled and explicit key policies. (FR-006) | Test: each key has rotation enabled. **Done (local): baseline_stack.py. Rotation test passes.**
- [x] T012 [US2] Add the log bucket (encrypted with the logs key, public access blocked, TLS-only policy, lifecycle rules, retention 1 year provisional). (FR-004) | Test: encryption, block public access, deny non-TLS, lifecycle present. **Done (local): baseline_stack.py. Encryption, public block, TLS-only and lifecycle tests pass.**
- [x] T013 [US2] Add a budget with thresholds and a notification target. The owner address comes from context. (FR-005) | Test: budget resource and notification exist. Not-run item: live delivery until deployed. **Done (local): baseline_stack.py. Template test passes. Live delivery NOT run.**
- [ ] T014 [US2] Add per-account audit, configuration recording, threat detection, and findings aggregation. Split anything that needs the management account into a documented separate step. (FR-004) | Test for what the stack creates. Separate step listed in `research.md`. **Partly done: GuardDuty, Config and Security Hub are in baseline_stack.py with tests. The organization-level notes in research.md are NOT written.**
- [ ] T015 [US2] **GATE** Deploy the baseline to staging after the user approves the `cdk diff`. (FR-003, FR-012) | Recorded diff, deploy output, test API call in the trail (US2 independent test), test budget notification (SC-007).

## Phase 5: User Story 3, private network and managed data tier in staging (P2)

**Goal**: network and data tier match the production design.
**Independent test**: no public route to data, TLS required, restore succeeds.

- [ ] T016 [US3] Record in `research.md`: interface endpoints versus NAT cost for `ap-south-1`, initial database and cache sizing, Valkey versus JDBC sessions, and the exact PostgreSQL 18 minor version (from `describe-db-engine-versions`). (Plan, FR-007, FR-008) | `research.md` with sources and dates.
- [x] T017 [US3] Write `network_stack.py`: three AZs, three tiers, no NAT, S3 gateway endpoint, interface endpoints for ECR (api and dkr), CloudWatch Logs, Secrets Manager. Security groups reference each other. (FR-007) | `test_network.py`: no internet route in data subnets, no NAT gateway, endpoints present, data-tier ingress only from the application tier (SC-008). **Done (local): network_stack.py. test_network.py passes, including SC-008.**
- [x] T018 [US3] Write `data_stack.py` database: PostgreSQL 18 Multi-AZ, encrypted, `rds.force_ssl=1`, automated backups with point-in-time recovery, deletion protection, final snapshot, retain on delete, termination protection. Backup retention comes from the RPO/RTO answer. (FR-008, FR-012) | `test_data.py` asserts each property. **Done (local): data_stack.py. test_data.py passes. Retention assumes option A.**
- [x] T019 [US3] Add the session store in `data_stack.py` (skip if T016 chooses JDBC sessions): encrypted in transit and at rest, reachable only from the application tier. (FR-009) | `test_data.py`: encryption flags and security group source. **Done (local): data_stack.py. test_data.py passes.**
- [x] T020 [US3] Add runtime and migration secrets with alternating-user rotation. Document the SQL grant bootstrap so the runtime role has no DDL rights. (FR-010) | Test: two secrets, rotation configured, no secret value in the template. Not-run item: grant check until deployed. **Done (local): data_stack.py and sql/bootstrap_roles.sql. Template tests pass. Privilege check NOT run (needs a database).**
- [ ] T021 [US3] **GATE** Deploy network and data stacks to staging after the user approves the `cdk diff`. (FR-003, FR-012) | Recorded diff and deploy output.
- [ ] T022 [US3] In staging: confirm a non-TLS connection is refused, confirm the data tier has no public route, and compare runtime and migration privileges. (FR-007, FR-008, FR-010) | Command output in `evidence/us3-live-checks.md`.
- [ ] T023 [US3] In staging: load a small known data set, run a point-in-time restore to a new instance, and verify schema and a non-empty row count. Record elapsed time. Fail the check if the source is empty. (FR-013, SC-005) | `evidence/restore-drill.md`.
- [ ] T024 [US3] Search the repository, synthesized templates, stack outputs, and logs for secret values. (FR-010, SC-006) | Recorded search commands and zero matches.

## Phase 6: User Story 4, keyless CI deployment identity (P3)

**Goal**: CI deploys without stored keys.
**Independent test**: a read-only call succeeds from main and is denied from an unapproved branch.

- [x] T025 [US4] Write `identity_stack.py`: GitHub OIDC provider and deployment role limited to the approved repository and branch. Scope permissions to the CDK bootstrap roles. (FR-011) | `test_identity.py`: trust conditions match repository and branch, no wildcard subject, no static key resources (SC-004). **Done (local): identity_stack.py. test_identity.py passes.**
- [ ] T026 [US4] **GATE** Deploy the identity stack to staging after the user approves the `cdk diff`. | Recorded diff and deploy output.
- [ ] T027 [US4] Run a CI job that assumes the role and performs a read-only call. Run a second job from an unapproved branch and confirm denial. (FR-011) | CI run links or output in `evidence/us4-ci.md`.
- [ ] T028 [US4] Search the repository and CI secrets for static cloud keys. (SC-004) | Recorded search, zero matches.

## Phase 7: Polish and close-out

- [ ] T029 [P] Write `infra/README.md` and a runbook section: deploy order, preview review, rollback, restore drill, secret rotation, the SQL grant bootstrap. (FR-012, FR-013) | Reviewed by the user. **Partly done: infra/README.md covers deploy order, restore drill and rotation. Awaiting user review.**
- [x] T030 [P] Verify scope: `git diff --stat` shows changes only in `infra/`, `specs/013-aws-infrastructure/`, the CI workflow, and docs. Confirm no application code or architecture view changed. (FR-015) | Output in `evidence/scope-check.md`. **Done (local): git status shows changes only in infra/, the workflow, specs/013 and AWS deployment docs.**
- [ ] T031 Re-run the regression commands from T002 and compare with the baseline. (Principle III) | Comparison in `evidence/regression.md`.
- [ ] T032 Update the AWS deployment plan and proposal status with what was and was not verified. Proposed views stay proposed. (FR-016) | Diff reviewed by the user.
- [ ] T033 **GATE** Final review: list verified requirements, unrun checks, and open risks, and ask the user to accept the feature. (Principle V) | Written acceptance.

## Dependencies and order

- T000 gates everything. T001 and T002 run first. T003 and T004 can run in parallel after T001.
- Phase 2 blocks all stories. US1 and US2 (both P1) can proceed in parallel after Phase 2, but T015 deploys only after US1 checks pass.
- US3 depends on T015 (keys and log bucket exist). US4 depends on Phase 2 only, but deploys after T015.
- T016 can start any time after T000 and must finish before T017 and T018.

## Requirement coverage

| Requirement | Tasks |
|---|---|
| FR-001 | T001, T004, T005, T010 |
| FR-002 | T004, T007, T008 |
| FR-003 | T000, T005, T015, T021 |
| FR-004 | T012, T014 |
| FR-005 | T006, T013 |
| FR-006 | T011 |
| FR-007 | T016, T017, T022 |
| FR-008 | T016, T018, T022 |
| FR-009 | T019 |
| FR-010 | T020, T022, T024 |
| FR-011 | T025, T027, T028 |
| FR-012 | T009, T015, T018, T021, T029 |
| FR-013 | T023, T029 |
| FR-014 | T000 (excluded by scope), T030 |
| FR-015 | T003, T030 |
| FR-016 | T002, T010, T032 and the evidence file in every task |

Every success criterion maps to a task: SC-001 (T004, T010), SC-002 (T008), SC-003 (T006), SC-004 (T025, T028), SC-005 (T023), SC-006 (T024), SC-007 (T013, T015), SC-008 (T017).
