# Feature Specification: F-010 Delivery Evidence

**Feature Branch**: Not created; no branch-creation hook is configured

**Created**: 2026-12-10

**Status**: Implemented with documented limitations; see
[tasks.md](./tasks.md) and [verification-report.md](./verification-report.md).

**Input**: User direction to continue to the next roadmap requirement; source: `docs/solution-plan.md` §7, F-010 Delivery and DEL-05, DEL-07, DEL-08, DEL-09.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Review release verification (Priority: P1)

The project owner reviews a complete record of AI-assisted test work, actual
test and coverage results, and the security review before presenting the
implemented bookstore for evaluation.

**Why this priority**: Reliable, honestly reported verification is the basis
for a credible delivery handoff.

**Independent Test**: A reviewer checks the report against the recorded
commands and results, confirms AI-generated test changes were reviewed by a
person, and verifies that security findings have explicit dispositions.

**Acceptance Scenarios**:

1. **Given** AI-assisted test suggestions were used, **When** the owner
   reviews the test report, **Then** it distinguishes generated suggestions
   from accepted tests and records human review and changes.
2. **Given** the project validation commands have run, **When** the report is
   reviewed, **Then** it records exact commands, pass/fail/skip counts,
   coverage results, and any checks not run.
3. **Given** a security review has findings, **When** the owner prepares the
   handoff, **Then** each finding has severity, evidence, and a recorded
   disposition; unresolved high-impact findings are visible and not presented
   as resolved.

---

### User Story 2 - Verify the documented API (Priority: P2)

A developer or reviewer exercises the documented API operations with
controlled non-production data and checks both returned results and expected
persistent effects.

**Why this priority**: Endpoint-level evidence complements automated tests and
demonstrates the required API and database behavior.

**Independent Test**: Run the endpoint collection in a local test environment,
then compare each recorded result with its expected response and, for writes,
the expected database effect.

**Acceptance Scenarios**:

1. **Given** the current API contract, **When** the collection is reviewed,
   **Then** every documented operation and method is represented with its
   preconditions and expected outcome.
2. **Given** a write operation is executed with controlled data, **When** its
   result is checked, **Then** the expected persisted effect is confirmed
   without using production data.
3. **Given** an operation cannot be run because a prerequisite or authorized
   test role is unavailable, **When** results are reported, **Then** it is
   marked blocked or not run rather than passed.

---

### User Story 3 - Prepare the delivery handoff (Priority: P3)

The project owner gives an evaluator accurate setup and verification
instructions, a reviewable change set, and a recording demonstrating the
implemented journey and its verification.

**Why this priority**: A clear handoff makes the completed implementation
reproducible and reviewable.

**Independent Test**: A reviewer follows the updated runbook in a clean local
environment, inspects the API documentation and review change, and watches
the recorded demonstration.

**Acceptance Scenarios**:

1. **Given** the README and runbook are updated, **When** a reviewer follows
   their setup and verification instructions, **Then** the documented steps
   match the observed commands and results.
2. **Given** a pull request is prepared, **When** the owner reviews it,
   **Then** it includes the API documentation and points to verification
   evidence; publication and reviewer-access changes occur only after
   explicit owner authorization.
3. **Given** a demonstration is recorded, **When** it is reviewed, **Then**
   it shows the agreed user journey without exposing secrets or real personal
   data, and it remains local unless sharing is explicitly authorized.

### Edge Cases

- A database or container prerequisite is unavailable: report affected
  checks as blocked; do not convert them to passes or silently skip them.
- An API operation requires an elevated role or CSRF state: use only
  authorized test identities and record the prerequisite and outcome.
- A security finding is unresolved: record its severity and disposition,
  identify any release block, and do not claim a clean review.
- Test logs, API responses, screenshots, or recordings contain credentials,
  payment data, or personal data: do not include the raw material in shared
  delivery artifacts.
- A test fails or produces an unexpected database effect: preserve the
  failure evidence and route remediation through the applicable approved
  bug/feature workflow.
- Pull-request publication, manager access, or video upload has not been
  authorized: keep the materials local and request approval before the
  external action.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The delivery MUST record AI-assisted test work, including its
  intent, the resulting test changes, human review, and any changes made before
  acceptance.
- **FR-002**: The verification report MUST record exact commands and actual
  outcomes, including passed, failed, skipped, blocked, and not-run checks,
  plus the coverage results produced by the selected test tooling.
- **FR-003**: The security review MUST record evidence-backed findings,
  severity, affected area, and disposition; it MUST distinguish unresolved
  findings from verified remediations.
- **FR-004**: The endpoint test collection MUST cover every operation and
  method in the current API contract and state the required role or other
  preconditions and expected outcome.
- **FR-005**: Execution evidence MUST confirm expected database effects for
  API operations that persist data, using non-production environments and
  controlled test data.
- **FR-006**: The README and runbook MUST describe the implemented feature
  scope, prerequisites, local setup, API documentation, and verification
  commands accurately; unverified hosting or deployment claims MUST NOT be
  presented as established.
- **FR-007**: The delivery MUST include a reviewable pull request containing
  API documentation and a link to verification evidence. Creating or
  publishing that pull request, granting manager/reviewer access, and
  uploading artifacts MUST wait for explicit user authorization.
- **FR-008**: The delivery MUST include a recording of the agreed
  demonstration journey. The recording MUST use controlled data and be
  reviewed for secrets and personal data before sharing.
- **FR-009**: The final handoff MUST link the test/coverage report, endpoint
  collection and results, security review, updated documentation, pull
  request, and demonstration recording; unavailable or unauthorized
  deliverables MUST be explicitly identified.

### Key Entities *(include if feature involves data)*

- **Endpoint test case**: An API operation, method, preconditions, controlled
  inputs, expected response, and expected persistent effect where applicable.
- **Verification record**: A command or review activity, its actual result,
  and evidence location.
- **Security finding**: An evidence-backed issue with severity, affected
  area, remediation or accepted disposition, and verification status.
- **Delivery evidence bundle**: The linked reports, API test materials,
  documentation, review change, and demonstration recording.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of documented API operations and methods are mapped to an
  endpoint test case, with every execution outcome recorded.
- **SC-002**: 100% of API write cases that execute have their expected
  persistent effect checked against controlled non-production data.
- **SC-003**: The verification report includes exact commands, result counts,
  actual coverage measurements, and an explicit list of blocked or unrun
  checks; it imposes no coverage threshold not present in approved project
  requirements.
- **SC-004**: Every AI-assisted test change has a recorded human review
  decision, and every security finding has a recorded disposition.
- **SC-005**: All setup and verification steps added to the README and
  runbook are exercised successfully or explicitly labelled unverified.
- **SC-006**: The completed handoff contains links to the required report,
  API test materials, security review, documentation, pull request, and
  demonstration recording, or identifies each item that remains blocked by
  authorization or prerequisites.

## Assumptions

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
