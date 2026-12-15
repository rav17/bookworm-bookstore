# Requirements Document

## Introduction

Migrated from `specs/010-delivery-evidence/spec.md`. Feature title: F-010 Delivery Evidence.

**Feature Branch**: Not created; no branch-creation hook is configured

**Created**: 2026-12-10

**Status**: Implemented with documented limitations; see
[tasks.md](tasks.md) and [verification-report.md](../../../specs/010-delivery-evidence/verification-report.md).

**Input**: User direction to continue to the next roadmap requirement; source: `docs/solution-plan.md` §7, F-010 Delivery and DEL-05, DEL-07, DEL-08, DEL-09.

### Assumptions

- F-010 is a delivery milestone for the already implemented F-001 through
  F-009 scope, not authorization to add new customer-facing functionality.
- The current API contract is the inventory source for endpoint and method
  coverage.
- Endpoint tests and demonstrations use local or otherwise approved
  non-production environments and synthetic or disposable data.
- The test report records actual coverage without inventing a required
  percentage; no coverage threshold is established by the roadmap or
  constitution.
- Pull-request publication, manager/reviewer access changes, and video
  upload are external actions requiring separate explicit authorization.
- Any defect found during verification is assessed and addressed through its
  own approved repair or feature workflow rather than silently expanding
  delivery scope.

## Glossary

- **Endpoint test case**: An API operation, method, preconditions, controlled
  inputs, expected response, and expected persistent effect where applicable.
- **Verification record**: A command or review activity, its actual result,
  and evidence location.
- **Security finding**: An evidence-backed issue with severity, affected
  area, remediation or accepted disposition, and verification status.
- **Delivery evidence bundle**: The linked reports, API test materials,
  documentation, review change, and demonstration recording.

## Requirements

### Requirement 1: Review release verification

**User Story:** As the project owner, I want to review a complete record of AI-assisted test work, actual test and coverage results, and the security review, so that I can present the implemented bookstore for evaluation with credible verification.

**Priority:** P1

**Notes**

- The project owner reviews a complete record of AI-assisted test work, actual
  test and coverage results, and the security review before presenting the
  implemented bookstore for evaluation.
- **Why this priority**: Reliable, honestly reported verification is the basis
  for a credible delivery handoff.
- **Independent Test**: A reviewer checks the report against the recorded
  commands and results, confirms AI-generated test changes were reviewed by a
  person, and verifies that security findings have explicit dispositions.

#### Acceptance Criteria

1. WHILE AI-assisted test suggestions were used, WHEN the owner reviews the test report THEN THE System SHALL distinguish generated suggestions from accepted tests and record human review and changes.
2. WHILE the project validation commands have run, WHEN the report is reviewed THEN THE System SHALL record exact commands, pass/fail/skip counts, coverage results, and any checks not run.
3. WHILE a security review has findings, WHEN the owner prepares the handoff THEN THE System SHALL give each finding severity, evidence, and a recorded disposition; unresolved high-impact findings SHALL be visible and not presented as resolved.
4. THE System SHALL ensure the delivery records AI-assisted test work, including its intent, the resulting test changes, human review, and any changes made before acceptance. (FR-001)
5. THE System SHALL ensure the verification report records exact commands and actual outcomes, including passed, failed, skipped, blocked, and not-run checks, plus the coverage results produced by the selected test tooling. (FR-002)
6. THE System SHALL ensure the security review records evidence-backed findings, severity, affected area, and disposition, and SHALL distinguish unresolved findings from verified remediations. (FR-003)
7. IF a database or container prerequisite is unavailable THEN THE System SHALL report affected checks as blocked, and SHALL NOT convert them to passes or silently skip them. (Edge case)
8. IF a security finding is unresolved THEN THE System SHALL record its severity and disposition, identify any release block, and SHALL NOT claim a clean review. (Edge case)
9. THE System SHALL ensure the verification report includes exact commands, result counts, actual coverage measurements, and an explicit list of blocked or unrun checks, and SHALL NOT impose a coverage threshold not present in approved project requirements. (SC-003)
10. THE System SHALL ensure every AI-assisted test change has a recorded human review decision and every security finding has a recorded disposition. (SC-004)

### Requirement 2: Verify the documented API

**User Story:** As a developer or reviewer, I want to exercise the documented API operations with controlled non-production data and check returned results and persistent effects, so that I have endpoint-level evidence of the required API and database behavior.

**Priority:** P2

**Notes**

- A developer or reviewer exercises the documented API operations with
  controlled non-production data and checks both returned results and expected
  persistent effects.
- **Why this priority**: Endpoint-level evidence complements automated tests and
  demonstrates the required API and database behavior.
- **Independent Test**: Run the endpoint collection in a local test environment,
  then compare each recorded result with its expected response and, for writes,
  the expected database effect.

#### Acceptance Criteria

1. WHILE the current API contract exists, WHEN the collection is reviewed THEN THE System SHALL represent every documented operation and method with its preconditions and expected outcome.
2. WHILE a write operation is executed with controlled data, WHEN its result is checked THEN THE System SHALL confirm the expected persisted effect without using production data.
3. WHILE an operation cannot be run because a prerequisite or authorized test role is unavailable, WHEN results are reported THEN THE System SHALL mark it blocked or not run rather than passed.
4. THE System SHALL ensure the endpoint test collection covers every operation and method in the current API contract and states the required role or other preconditions and expected outcome. (FR-004)
5. THE System SHALL ensure execution evidence confirms expected database effects for API operations that persist data, using non-production environments and controlled test data. (FR-005)
6. IF an API operation requires an elevated role or CSRF state THEN THE System SHALL use only authorized test identities and record the prerequisite and outcome. (Edge case)
7. IF a test fails or produces an unexpected database effect THEN THE System SHALL preserve the failure evidence and route remediation through the applicable approved bug/feature workflow. (Edge case)
8. THE System SHALL map 100% of documented API operations and methods to an endpoint test case, with every execution outcome recorded. (SC-001)
9. THE System SHALL check the expected persistent effect against controlled non-production data for 100% of API write cases that execute. (SC-002)

### Requirement 3: Prepare the delivery handoff

**User Story:** As the project owner, I want to give an evaluator accurate setup and verification instructions, a reviewable change set, and a recording of the implemented journey, so that the completed implementation is reproducible and reviewable.

**Priority:** P3

**Notes**

- The project owner gives an evaluator accurate setup and verification
  instructions, a reviewable change set, and a recording demonstrating the
  implemented journey and its verification.
- **Why this priority**: A clear handoff makes the completed implementation
  reproducible and reviewable.
- **Independent Test**: A reviewer follows the updated runbook in a clean local
  environment, inspects the API documentation and review change, and watches
  the recorded demonstration.

#### Acceptance Criteria

1. WHILE the README and runbook are updated, WHEN a reviewer follows their setup and verification instructions THEN THE System SHALL ensure the documented steps match the observed commands and results.
2. WHILE a pull request is prepared, WHEN the owner reviews it THEN THE System SHALL ensure it includes the API documentation and points to verification evidence; publication and reviewer-access changes SHALL occur only after explicit owner authorization.
3. WHILE a demonstration is recorded, WHEN it is reviewed THEN THE System SHALL ensure it shows the agreed user journey without exposing secrets or real personal data, and it SHALL remain local unless sharing is explicitly authorized.
4. THE System SHALL ensure the README and runbook describe the implemented feature scope, prerequisites, local setup, API documentation, and verification commands accurately; unverified hosting or deployment claims SHALL NOT be presented as established. (FR-006)
5. THE System SHALL ensure the delivery includes a reviewable pull request containing API documentation and a link to verification evidence. Creating or publishing that pull request, granting manager/reviewer access, and uploading artifacts SHALL wait for explicit user authorization. (FR-007)
6. THE System SHALL ensure the delivery includes a recording of the agreed demonstration journey. The recording SHALL use controlled data and SHALL be reviewed for secrets and personal data before sharing. (FR-008)
7. THE System SHALL ensure the final handoff links the test/coverage report, endpoint collection and results, security review, updated documentation, pull request, and demonstration recording; unavailable or unauthorized deliverables SHALL be explicitly identified. (FR-009)
8. IF test logs, API responses, screenshots, or recordings contain credentials, payment data, or personal data THEN THE System SHALL NOT include the raw material in shared delivery artifacts. (Edge case)
9. IF pull-request publication, manager access, or video upload has not been authorized THEN THE System SHALL keep the materials local and request approval before the external action. (Edge case)
10. THE System SHALL ensure all setup and verification steps added to the README and runbook are exercised successfully or explicitly labelled unverified. (SC-005)
11. THE System SHALL ensure the completed handoff contains links to the required report, API test materials, security review, documentation, pull request, and demonstration recording, or identifies each item that remains blocked by authorization or prerequisites. (SC-006)
