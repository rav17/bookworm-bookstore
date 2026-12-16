# Implementation Plan: AWS Infrastructure Foundation

**Branch**: Not created | **Date**: 2026-12-15 | **Spec**: [spec.md](./spec.md)
**Input**: Feature specification from `specs/013-aws-infrastructure/spec.md`
**Status**: Draft, awaiting review. Do not generate or run tasks until the specification is approved and this plan is reviewed.

## Summary

Define the Phase 1 (foundation) and Phase 2 (network and data tier) infrastructure from the [AWS deployment plan](../../docs/architecture/solution/proposed/aws-deployment/deployment-plan.md) as AWS CDK code in Python, under a new `infra/` folder. CI synthesizes and checks it with no AWS credentials. Deployment to staging is a separate, explicitly approved step. The design follows the six AWS Well-Architected pillars, and the mapping is in [Well-Architected alignment](#well-architected-alignment).

## Technical Context

**Language/Version**: Python 3.11 (installed locally: 3.11.9). Pin the CI version at T001 after confirming `aws-cdk-lib` support. Node.js 24 for the CDK CLI (installed: v24.14.1, CDK CLI 2.1142.0).
**Primary Dependencies**: `aws-cdk-lib` (latest on PyPI today: 2.279.0), `constructs` (10.8.1), `cdk-nag` (3.1.0). Exact pins are set in `infra/requirements.txt` at T001 and re-verified then. The CLI and library versions are different tracks. T001 records both and checks they are compatible.
**Storage**: Amazon RDS for PostgreSQL 18 (Multi-AZ instance), ElastiCache Serverless for Valkey (session store candidate), S3 for logs.
**Testing**: `pytest` with CDK `assertions` on synthesized templates, plus `cdk-nag` aspects. One restore drill in staging.
**Target Platform**: AWS, `ap-south-1`, staging account first.
**Project Type**: Infrastructure as code beside the existing `backend/` and `frontend/` projects.
**Performance Goals**: None set. Sizing waits for the traffic estimate. Initial database and cache sizes are placeholders recorded in `research.md` and tuned in the later load-test phase.
**Constraints**: No AWS credentials in CI for synthesis. No secrets in the repository. No NAT gateway. Data tier has no internet route. India-only data residency (primary Region `ap-south-1`).
**Scale/Scope**: Four stacks (baseline, network, data, deployment identity). One staging environment first. No production resources.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Result | Evidence or note |
|---|---|---|
| I. Intent before implementation | Pass | This specification and plan precede any code. Related docs are updated with the plan. |
| II. Evidence-based brownfield changes | Pass | Facts about the repo and AWS were inspected and recorded in the [deployment plan](../../docs/architecture/solution/proposed/aws-deployment/deployment-plan.md#facts-verified-on-2026-12-15). The change adds a folder and does not alter application behavior. Baseline test results are recorded at T002. |
| III. Verifiable outcomes | Pass (planned) | Each requirement maps to a task and a check in the [traceability table](#traceability). Unrun checks must be listed as not run. |
| IV. Bounded exploration | N/A | No spike is proposed. If Valkey versus JDBC sessions needs one, it gets its own bounded spike. |
| V. Explicit review and scope control | Open | Approval is required after the specification, after this plan, and after tasks and analysis. No deployment is authorized. |
| VI. Capstone stack and engineering standards | Pass with recorded deviation | PostgreSQL 18 is kept. Java, Spring Boot, OpenAPI and React are unaffected. Python for infrastructure is a user decision and the constitution does not mandate an infrastructure language. No PAN/CVV storage, server-side pricing and authorization, and no secrets in the repo are preserved. |

### AI-codegen checklist (engineering standards section 10)

The checklist targets API features. For an infrastructure feature, each item is answered below.

| Item | Result |
|---|---|
| Traceable to requirement id and acceptance criterion | Applies. See [traceability](#traceability). |
| OpenAPI contract updated first | N/A. No API change. |
| Package-by-feature, constructor injection, no cross-module access | N/A to Java. The CDK code uses one stack per concern with explicit cross-stack references. |
| No JPA entity across the controller boundary | N/A. |
| Schema change is a new Flyway migration | N/A. No schema change. This feature only provisions the database. |
| `ddl-auto=validate`, `open-in-view=false` | Preserved. Not touched. |
| Money, LAZY, FK indexes, DB constraints | N/A. |
| Deny-by-default security, ownership checks | N/A to the application. The equivalent here is deny-by-default security groups and least-privilege roles (FR-007, FR-011). |
| Passwords, throttling, server-side pricing, idempotency, stock, state machine | N/A. |
| PAN/CVV/passwords/tokens/secrets never stored or logged | Applies. FR-010, FR-015, SC-006. |
| Errors, CORS, actuator/Swagger | N/A. Later compute increment. |
| No secrets in git, dependencies pinned and scanned | Applies. Pins in `requirements.txt`. Add a Python dependency audit (`pip-audit`) to CI. Dependency-Check currently covers the Java side. |
| Tests for new behavior, no H2 | Applies in spirit. Template assertion tests and a real restore drill. No mocks of AWS in place of the drill. |
| `Clock` for time, no `double` for money | N/A. |
| Build/test commands and results recorded, unrun checks listed | Applies. FR-016. |

**Recorded deviation:** the checklist has no infrastructure section. This plan proposes adding one after approval (see [Follow-ups](#follow-ups)). No existing rule is bypassed.

## Well-Architected alignment

| Pillar | Design choice in this feature | Requirement |
|---|---|---|
| Operational excellence | Everything is code with a reviewable preview. Policy checks gate every change. Runbook entries for restore. | FR-001, FR-002, FR-012, FR-016 |
| Security | Separate accounts, deny-by-default network, customer-managed keys, TLS-only database, separate runtime and migration credentials, rotation, keyless CI, audit and detection baseline. | FR-003, FR-004, FR-006 to FR-011 |
| Reliability | Three-AZ network, Multi-AZ database, automated backups with point-in-time recovery, retained stateful resources, verified restore. | FR-007, FR-008, FR-012, FR-013 |
| Performance efficiency | Managed services chosen for the access pattern. Sizing deferred to measured load rather than guessed. | Assumptions, deferred to later load test |
| Cost optimization | Tags, budgets, no NAT gateway, serverless cache, Graviton database class where supported. Endpoint cost versus NAT compared in `research.md`. | FR-005, FR-007 |
| Sustainability | Right-sized starting capacity, serverless cache, lifecycle rules on log storage. | FR-004, Assumptions |

## Project Structure

### Documentation (this feature)

```text
specs/013-aws-infrastructure/
├── spec.md      # this feature's specification (draft)
├── plan.md      # this file
├── tasks.md     # task list (draft)
├── research.md  # created during implementation: sizing, endpoint vs NAT cost, Valkey vs JDBC sessions
└── evidence/    # created during implementation: command output and results
```

### Source code (repository root)

```text
infra/
├── app.py                      # CDK app entry, selects environment from context
├── cdk.json
├── requirements.txt            # pinned runtime dependencies
├── requirements-dev.txt        # pinned test and audit dependencies
├── bookworm_infra/
│   ├── config.py               # environment settings (account/region come from context, not code)
│   ├── tags.py                 # required tags applied as an Aspect
│   ├── nag.py                  # cdk-nag setup and suppressions with mandatory reasons
│   └── stacks/
│       ├── baseline_stack.py   # KMS keys, log bucket, Budgets, account-level detection hooks
│       ├── network_stack.py    # VPC, subnets, security groups, endpoints
│       ├── data_stack.py       # RDS, Valkey, secrets, rotation
│       └── identity_stack.py   # GitHub OIDC provider and deployment role
└── tests/
    ├── test_baseline.py
    ├── test_network.py
    ├── test_data.py
    ├── test_identity.py
    └── test_nag.py
```

**Structure decision**: A top-level `infra/` project beside `backend/` and `frontend/`. One stack per concern keeps stateful resources (data) separate from replaceable ones (network, identity), so a change to one cannot replace another's data.

Organization-level controls (organization trail, service control policies, delegated administrators) must be created from the management account. They may not fit in the same CDK app. Whether they do depends on the answer to the account-structure clarification in FR-003. Until then, `baseline_stack.py` covers per-account controls only, and organization-level controls are listed as a manual or separate step in `research.md`.

## Design notes

- **Environment selection**: account and Region come from CDK context and environment variables. No account id is hard-coded in source.
- **Stack separation**: `data_stack` uses termination protection and `RemovalPolicy.RETAIN` or `SNAPSHOT` on stateful resources (FR-012).
- **Network**: three AZs, three tiers. Interface endpoints for ECR (api and dkr), CloudWatch Logs, and Secrets Manager. Gateway endpoint for S3. Security groups reference each other, not CIDR ranges, and the data tier allows ingress only from the application tier security group (FR-007, SC-008).
- **Database**: PostgreSQL 18, Multi-AZ instance, storage encryption with the database key, `rds.force_ssl=1` through a parameter group, automated backups with a retention period set after the RPO/RTO answer, deletion protection on, final snapshot on delete. Minor version pinned at provisioning from `describe-db-engine-versions`.
- **Session store**: ElastiCache Serverless for Valkey with TLS and at-rest encryption, in the data tier. It is provisioned but unused until the application session change is approved (FR-009). If the Valkey-versus-JDBC spike favors JDBC sessions, this resource is removed before deployment.
- **Secrets**: two database secrets (runtime, migration). Rotation uses the alternating-user scheme. Grants are set so the runtime role cannot run DDL. The grant step is a documented bootstrap action in the runbook, because CDK does not run SQL (assumption to verify at T020).
- **CI identity**: a GitHub OIDC provider and a role whose trust policy matches the repository and the main branch only. Permissions are scoped to this feature's stacks. CDK bootstrap roles are used for deployment, and the CI role may only assume those.
- **Policy checks**: `cdk-nag` AWS Solutions pack applied to every stack. A helper requires a non-empty reason for every suppression, and a test fails if one is empty (FR-002, spec User Story 1).
- **Tagging**: a CDK Aspect applies required tags. A test enumerates taggable resources and fails on any missing tag (SC-003).
- **No credentials at synth**: Availability Zones are supplied through context with a documented default list for `ap-south-1`, so synthesis never calls AWS (FR-001, SC-001).

## Traceability

| Requirement | Design element | Verification |
|---|---|---|
| FR-001 | `infra/` app, `cdk synth` and `cdk diff` | CI job `synth` with no AWS credentials. SC-001. |
| FR-002 | `nag.py`, `test_nag.py` | Deliberate-violation test (SC-002). Empty-reason test. |
| FR-003 | Context-based environment selection, separate accounts | Account structure answer recorded. No production stack deployable without the approval flag. |
| FR-004 | `baseline_stack.py` plus organization-level notes | Staging test API call visible in the trail. Not-run items listed if organization-level steps are manual. |
| FR-005 | `tags.py`, Budgets in `baseline_stack.py` | `test_baseline.py` tag test (SC-003). Test notification (SC-007). |
| FR-006 | KMS keys in `baseline_stack.py` | Assertion that every data resource references a customer-managed key with rotation. |
| FR-007 | `network_stack.py` | `test_network.py`: no data-tier internet route, no NAT, endpoints present, ingress-source assertion (SC-008). |
| FR-008 | `data_stack.py` | `test_data.py`: Multi-AZ, encrypted, `force_ssl`, backups, deletion protection. Live TLS-refusal check in staging. |
| FR-009 | `data_stack.py` | `test_data.py`: encryption and security group. |
| FR-010 | `data_stack.py` secrets and rotation | Search for secret values in repo, templates, outputs, and logs (SC-006). Privilege comparison in staging. |
| FR-011 | `identity_stack.py` | `test_identity.py`: trust policy conditions, no static keys (SC-004). Read-only CI call. |
| FR-012 | Removal policies, termination protection, `cdk diff` review | Assertion tests. Reviewed diff recorded. |
| FR-013 | Restore drill procedure in runbook | Staging restore and check (SC-005). |
| FR-014 | None (explicitly excluded) | Confirm no resource is created in another Region. |
| FR-015 | Scope | `git diff` shows no change outside `infra/`, `specs/013-*`, CI config, and docs. |
| FR-016 | `evidence/` folder | Recorded commands and results. |

## Risks and open points

| Risk | Effect | Handling |
|---|---|---|
| Organization-level controls need the management account | Part of FR-004 may not be in CDK | Resolve through the FR-003 clarification. List as separate step. |
| RPO/RTO answer changes the database mode | Rework in `data_stack.py` | Gate before T018. Plan assumes option A. |
| `ap-south-2` disabled | DR resources cannot exist | Excluded by FR-014. |
| Rotation Lambda and SQL grants are not pure CDK | Manual bootstrap step | Documented runbook step, recorded as such. |
| Interface endpoint cost versus NAT | Cost may exceed a NAT gateway at low traffic | Compare in `research.md` before the network stack deploys. |
| Pinned CDK and nag versions drift | Build breaks on update | Pin, and review updates deliberately. |
| Python added as a third language | More tooling to maintain | Accepted by the user. CI installs from pinned requirements. |

## Follow-ups

- Add an infrastructure section to the section 10 checklist in `docs/engineering-standards.md` (needs approval, since it changes a governing document).
- After approval of this feature, update the architecture documentation to link the `infra/` project. The proposed views stay proposed until deployed and observed.
- Later specifications: container image and ECS service, shared sessions, liveness endpoint, payment gateway adapter, edge and WAF, release pipeline, data-protection features.

## Complexity Tracking

No constitution violations require justification. The one noted deviation (checklist wording for infrastructure) is recorded above.
