# Feature Specification: AWS Infrastructure Foundation

**Feature Branch**: Not created
**Created**: 2026-12-15
**Status**: Draft, awaiting review. Not approved for planning, tasks, or implementation.
**Input**: User approved producing the specification, plan, and tasks (option 1) for the Phase 1 and Phase 2 work in the [AWS deployment plan](../../docs/architecture/solution/proposed/aws-deployment/deployment-plan.md). Infrastructure language chosen by the user: AWS CDK in Python.

## Scope and Review Boundary

This is a new platform increment, not a change to the F-001 to F-012 application features. It defines the cloud foundation that later increments (container image, session sharing, production payment gateway, edge, and release pipeline) depend on.

The specification describes what the foundation must provide and why. How it is built is in the [plan](./plan.md). Region (`ap-south-1`), production environment, no custom domain, and data-protection scope are decisions the user already recorded in the [Well-Architected proposal](../../docs/architecture/solution/proposed/aws-deployment/well-architected-proposal.md).

In scope:
- Infrastructure defined as reviewable code, with automated security and policy checks.
- Account structure, audit and threat-detection baseline, encryption keys, cost controls.
- A private network and a managed data tier (PostgreSQL, session store, secrets) in a staging environment.
- A CI deployment identity that uses short-lived credentials.
- A verified database backup restore in staging.

Out of scope (separate specifications and approvals):
- Container image, compute service, load balancer, auto scaling, and the migration task.
- Storefront hosting, CDN, web application firewall, and custom domain.
- Any application code change, including shared sessions, liveness endpoint, graceful shutdown, and the production payment gateway.
- Data-protection application features (consent, export, erasure).
- Production-account resources and any production deployment.
- Cross-Region disaster-recovery resources, pending [FR-014](#functional-requirements).
- Changes to the accepted architecture views.

Deploying any resource to an AWS account is not authorized by approving this specification. Each deployment needs its own explicit approval.

## User Scenarios & Testing

### User Story 1 - Reviewable, policy-checked infrastructure (Priority: P1)

A platform engineer proposes an infrastructure change as a code change. Reviewers can see exactly which resources would be added, changed, or removed. Automated checks reject changes that break the security or policy rules before anyone can apply them.

**Why this priority**: Every other story depends on a safe way to change infrastructure. Without it, later changes are manual and unreviewable.

**Independent Test**: Run the synthesis and policy checks in CI with no AWS credentials. Introduce a deliberate violation (for example, a public database) and confirm the build fails.

**Acceptance Scenarios**:
1. **Given** the repository at a commit, **When** CI runs the infrastructure checks, **Then** the templates are produced without AWS credentials and all tests pass.
2. **Given** a change that makes a data-tier resource publicly reachable, **When** CI runs, **Then** the build fails and names the offending resource.
3. **Given** a policy finding that must be suppressed, **When** the suppression has no written reason, **Then** the build fails.
4. **Given** a change to a stateful resource, **When** a reviewer views the change preview, **Then** replacement or removal of data stores is clearly flagged.

---

### User Story 2 - Secure, auditable account baseline (Priority: P1)

A security owner needs every account to record who did what, detect threats, aggregate findings, encrypt data under keys the organization controls, and alert on cost overruns, before any workload runs.

**Why this priority**: These controls must exist before data or workloads do. Adding them after launch leaves a gap in audit history. The data-protection scope the user recorded depends on them.

**Independent Test**: In staging, perform a test API call and confirm it appears in the audit trail. Trigger a test budget notification and confirm the named owner receives it.

**Acceptance Scenarios**:
1. **Given** a new account, **When** the baseline is applied, **Then** audit logging, configuration recording, threat detection, and findings aggregation are active and their logs are encrypted.
2. **Given** any resource created by this feature, **When** it is inspected, **Then** it carries the required cost-allocation tags.
3. **Given** spending that crosses a configured threshold, **When** the threshold is reached, **Then** the named owner is notified.
4. **Given** each class of data (database, secrets, logs, object storage, container images), **When** its encryption is inspected, **Then** it uses a customer-managed key with rotation enabled.

---

### User Story 3 - Private network and managed data tier in staging (Priority: P2)

An application engineer needs a network and data tier in staging that matches the production design, so the later compute and application increments have somewhere to run.

**Why this priority**: It depends on Stories 1 and 2, and it is the first story that holds data.

**Independent Test**: Deploy to staging (after separate approval). Confirm the data tier has no public route, accepts connections only from the application security group, and a point-in-time restore produces a working database.

**Acceptance Scenarios**:
1. **Given** the network, **When** its routes and security rules are inspected, **Then** data-tier resources have no route to or from the internet and accept connections only from the application tier.
2. **Given** the database, **When** a client connects without TLS, **Then** the connection is refused.
3. **Given** automated backups, **When** a restore to a point in time is performed in staging, **Then** the restored database starts and passes a schema and row-count check against the source.
4. **Given** the database credentials, **When** the repository, templates, stack outputs, and logs are searched, **Then** no secret value appears.
5. **Given** separate runtime and migration credentials, **When** their privileges are compared, **Then** the runtime credential cannot change the schema.
6. **Given** a stack deletion request, **When** it is applied to staging or production, **Then** the database and its backups are retained unless deletion is explicitly approved.

---

### User Story 4 - Keyless CI deployment identity (Priority: P3)

A release engineer needs CI to deploy infrastructure without any stored long-lived cloud access keys.

**Why this priority**: It is needed before automated deployment, but the earlier stories can be reviewed and checked without it.

**Independent Test**: Inspect repository and CI secrets for static cloud keys (none expected). Run a CI job that assumes the deployment role and performs a read-only call.

**Acceptance Scenarios**:
1. **Given** a CI run on the main branch, **When** it needs cloud access, **Then** it obtains short-lived credentials by federation.
2. **Given** a CI run from a fork or an unapproved branch, **When** it requests the deployment role, **Then** access is denied.
3. **Given** the deployment role, **When** its permissions are reviewed, **Then** they are limited to the resources this feature manages.

### Edge Cases

- A synthesized template depends on a value only known at deploy time (for example, an Availability Zone list). The checks must still run without credentials.
- A policy finding is a false positive. The suppression is recorded with a reason and reviewed, not silently ignored.
- An update would replace the database. The preview must show it, and the retention policy must prevent data loss.
- Secret rotation runs while the application holds a connection. Alternating-user rotation is required, because ECS injects secrets only at task start.
- The restore test is run on a database with no data. It must fail rather than pass vacuously.
- A required Region is not enabled in the account. The deployment must fail early with a clear message and not partially apply.
- Costs exceed the budget before the owner reads the notification. A hard spending cap is not part of this feature.

## Requirements

### Functional Requirements

- **FR-001**: The infrastructure MUST be defined as code in this repository, reviewable as a change preview, and synthesizable in CI without AWS credentials.
- **FR-002**: CI MUST run automated policy and security checks and MUST fail the build on any finding that is not suppressed with a written reason.
- **FR-003**: The infrastructure MUST target separate staging and production accounts. No production resource is created by this feature without separate approval. [NEEDS CLARIFICATION: account structure and ownership. Does an AWS Organization exist, which account is the management account, and who owns the production account?]
- **FR-004**: Each account MUST have audit logging, configuration recording, threat detection, and security-findings aggregation enabled, with logs encrypted. Log retention MUST default to 1 year for security-relevant logs, pending confirmation by counsel.
- **FR-005**: Every resource MUST carry cost-allocation tags (at least environment, feature, and owner). A budget MUST notify a named owner at defined thresholds.
- **FR-006**: Each data class (database, secrets, logs, object storage, container images) MUST use a customer-managed encryption key with rotation enabled.
- **FR-007**: The network MUST span three Availability Zones with separate public, application, and data tiers. Data-tier resources MUST have no internet route. Access to AWS services from private tiers MUST use private endpoints. No NAT gateway is created by this feature.
- **FR-008**: The database MUST be a managed PostgreSQL 18 instance, deployed Multi-AZ, encrypted at rest, requiring TLS, with automated backups and point-in-time recovery, deletion protection, and a retained final snapshot. [NEEDS CLARIFICATION: RPO and RTO targets decide between Multi-AZ instance and Aurora. The plan assumes Multi-AZ instance (option A) until the user decides.]
- **FR-009**: A shared session store MUST be provisioned, encrypted in transit and at rest, and reachable only from the application tier. It MUST NOT be a prerequisite for application behavior until the application session change is specified and approved.
- **FR-010**: Database runtime and migration credentials MUST be separate, stored in a managed secret service, rotated by an alternating-user scheme, and never present in the repository, templates, stack outputs, or logs. The runtime credential MUST NOT be able to change the schema.
- **FR-011**: CI MUST authenticate to AWS with short-lived federated credentials. No long-lived access keys may exist for CI. The deployment role MUST be restricted to approved repositories and branches and to the resources this feature manages.
- **FR-012**: Stateful resources MUST be retained when their stack is deleted. A change preview MUST be produced and reviewed before any change is applied to a persistent environment.
- **FR-013**: A point-in-time restore MUST be performed and verified in staging before this feature is declared complete.
- **FR-014**: Cross-Region disaster-recovery resources are NOT created by this feature. [NEEDS CLARIFICATION: DR Region. `ap-south-2` is disabled for the account today. Enabling it needs user approval, and Mumbai-to-Hyderabad backup replication is unverified.]
- **FR-015**: This feature MUST NOT change application code, the accepted architecture views, or existing API contracts. It MUST NOT store or log card PAN or CVV, and MUST keep secrets out of the repository.
- **FR-016**: Each phase MUST record the commands run, their results, and any checks not run, in this feature's folder.

### Key Entities

- **Environment**: A staging or production deployment target, owned by one AWS account.
- **Baseline**: The audit, detection, key, tagging, and budget controls present in every account.
- **Network tier**: Public, application, or data subnets with their routing and access rules.
- **Data tier**: The managed PostgreSQL database, session store, and the secrets that protect access to them.
- **Deployment identity**: The federated role CI uses to apply infrastructure.

## Success Criteria

### Measurable Outcomes

- **SC-001**: The full infrastructure check suite (synthesis, policy checks, tests) runs in CI with zero AWS credentials and completes with zero unsuppressed findings.
- **SC-002**: A deliberately introduced public-database change fails CI in a recorded test. The test passes once the change is reverted.
- **SC-003**: 100% of taggable resources carry the required tags, verified by an automated test.
- **SC-004**: Zero static cloud access keys exist in the repository, CI secrets, or the deployment role's trust policy.
- **SC-005**: In staging, a restored database passes the schema and non-empty row-count check, and the elapsed restore time is recorded as input to the RTO decision.
- **SC-006**: Zero secret values appear in the repository, synthesized templates, stack outputs, or logs, verified by a recorded search.
- **SC-007**: A test budget notification reaches the named owner within the time the budget service documents.
- **SC-008**: An automated test confirms no data-tier security rule allows ingress from any source other than the application tier.

## Assumptions

- Region is `ap-south-1`. Production is the eventual target, and staging is the first deployment target.
- The user will provide account details, the budget owner, and the notification address before any deployment.
- The infrastructure language is AWS CDK in Python (user decision). CDK and policy-check versions are pinned in the plan after checking current support.
- The payment provider, custom domain, and traffic and budget numbers are not needed for this feature. They affect later increments.
- The RDS Multi-AZ instance mode is used for PostgreSQL 18 until the RPO and RTO decision. PostgreSQL 18.1 to 18.7 exist in `ap-south-1`. Multi-AZ instance support for the chosen minor version is confirmed at provisioning.
- No NAT gateway is needed now, because the application makes no outbound internet calls. A real payment gateway adapter will likely change this, and it will be re-costed then.
- Log retention of 1 year is a provisional default, not legal advice.
