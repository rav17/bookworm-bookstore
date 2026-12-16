# AWS deployment plan (proposed)

## Status and scope

**Status:** Draft plan, awaiting user review. Proposed only. Not accepted, not implemented, not current state.

This plan sequences the work needed to run Book Worm (Spring Boot API, PostgreSQL, React storefront) on AWS. It builds on the [Well-Architected revision](./well-architected-proposal.md), which holds the target architecture, decisions, and references. This plan does not repeat them. It adds order, entry and exit criteria, ownership of the open decisions, and verification per phase.

Phases 1 and 2 are specified in [specs/013-aws-infrastructure](../../../../../specs/013-aws-infrastructure/spec.md) (draft, awaiting review). Local CDK code and tests for them exist in [infra/](../../../../../infra/README.md). It has not been deployed, and its evidence and open items are in [implementation-evidence.md](../../../../../specs/013-aws-infrastructure/evidence/implementation-evidence.md).

Nothing here authorizes AWS resources, infrastructure code, application changes, or deployment. Under constitution Principle I and V, each phase below needs its own approval, and each application change needs a specification first. Under Principle VI, every feature plan must pass the AI-codegen checklist in `docs/engineering-standards.md` section 10.

## Facts verified on 2026-12-15

| Fact | How checked | Consequence |
|---|---|---|
| RDS for PostgreSQL engine versions 18.1, 18.2, 18.3, 18.4, 18.6, and 18.7 exist in `ap-south-1`. | `aws rds describe-db-engine-versions --engine postgres --region ap-south-1` | Resolves the open item "PostgreSQL 18.x in Mumbai". Constitution Principle VI (PostgreSQL 18) can be met with RDS. |
| `ap-south-2` (Hyderabad) is **disabled** for this account (`not-opted-in`). | `aws account get-region-opt-status`, `aws ec2 describe-regions --all-regions` | Any disaster-recovery resource in `ap-south-2` needs the Region enabled first. Enabling a Region is an account change that needs user approval. |
| `ap-south-1` lists `ap-south-2` among RDS replication source Regions. | `aws rds describe-source-regions --region ap-south-1` | This is the reverse direction (Hyderabad to Mumbai). Mumbai to Hyderabad cannot be queried until `ap-south-2` is enabled, so it stays unverified. |
| Engine 18.4 does not report Global Database support for RDS for PostgreSQL. | `describe-db-engine-versions`, `SupportsGlobalDatabases=False` | This is the RDS engine, not Aurora. It does not answer the Aurora Global Database question for RPO/RTO option C. |
| `MockPaymentGateway` is token-driven (`tok_success`, `tok_declined`, and others) and keeps all state in in-memory maps. Lines 30 to 130 were read. | Source review | Confirms it can never be a production gateway. Production needs a real adapter behind the `PaymentGateway` port. |
| The repository has no Dockerfile, no CI workflow, and no infrastructure code. | File scan | Phases 1, 3 and 5 below create these from nothing. |
| Only one AWS account (`808025931409`) is visible to the current credentials. | `aws sts get-caller-identity` | The multi-account structure recommended for production does not exist yet. |

No AWS resource was created or changed to obtain these facts.

## Assumptions

- Region `ap-south-1`, production environment, no custom domain, data-protection controls in scope. These are the user's recorded decisions.
- RPO and RTO are not yet chosen. The plan makes that decision a Phase 0 gate, because it sets the database mode.
- Infrastructure is defined in AWS CDK in Python (the user's choice). The repository then uses three languages: Java (backend), TypeScript (storefront), and Python (infrastructure). The constitution does not mandate an infrastructure language. CI needs Python 3.x with a pinned `requirements.txt` (`aws-cdk-lib`, `constructs`, `cdk-nag`) and the Node.js CDK CLI. Infrastructure code lives in an `infra/` folder, with `pytest` assertion tests on the synthesized templates.

## Well-Architected alignment by phase

| Pillar | Where this plan enforces it |
|---|---|
| Operational excellence | Phase 1 (IaC, `cdk-nag`, OIDC pipeline), phase 5 (pipeline), phase 7 (runbooks, game day) |
| Security | Phase 1 (accounts, KMS, CloudTrail, GuardDuty), phase 3 (private network, secrets), phase 6 (WAF) |
| Reliability | Phase 2 (Multi-AZ data tier, backups), phase 4 (health checks, graceful shutdown), phase 7 (failover and restore drills) |
| Performance efficiency | Phase 6 (CloudFront caching), phase 7 (load test, pool sizing) |
| Cost optimization | Phase 0 (budget), phase 1 (tags, Budgets), phase 7 (right-sizing, Savings Plans decision) |
| Sustainability | Phase 3 (Graviton, scale-in), phase 7 (right-sizing review) |

Phase 7 closes with an AWS Well-Architected Tool review of the production workload. The review result is recorded in this folder.

## Phases

### Phase 0: Decisions and approvals

Blocks everything else.

| Decision | Owner | Needed because |
|---|---|---|
| RPO and RTO (options A, B, C in the proposal) | User | Sets RDS Multi-AZ instance versus Aurora, and the DR design. |
| Enable `ap-south-2` in the account | User | Required only if DR resources go to Hyderabad. Alternative: DR in another Region, which gives up the India-only data rule. |
| Payment provider | User | Production launch blocker. Choose hosted card fields so the application never sees PAN or CVV. |
| Custom domain | User | Without one, the CloudFront-to-ALB hop is HTTP and the URL is `cloudfront.net`. |
| Monthly budget and expected traffic | User | Sizing, and the NAT versus VPC endpoint choice. |
| Account structure and incident owner | User | Production, staging, and a security/log account. A named person must own breach response. |
| DPDP scope, log retention, minimum sign-up age | Counsel | The Rules text was not read. See the proposal. |

**Exit:** each row has a recorded answer, and the proposal is updated to match.

### Phase 1: Foundation (accounts, security baseline, pipeline skeleton)

- Create staging and production accounts under AWS Organizations. Apply service control policies. Require MFA for human operators.
- Create the CDK app with stacks for network, data, application, and edge. Run `cdk-nag` in CI. Fail the build on findings that are not explicitly suppressed with a reason.
- Configure GitHub OIDC roles for CI. No long-lived access keys.
- Enable CloudTrail (organization trail), GuardDuty, AWS Config, Security Hub, and AWS Budgets. Apply cost-allocation tags.
- Create KMS keys per data class (database, secrets, logs, S3, ECR).

**Exit:** `cdk synth` and `cdk-nag` pass in CI. A staging account deploys an empty network stack through the pipeline.

### Phase 2: Network and data tier

- VPC across three AZs: public subnets (only what CloudFront VPC origin requires), private app subnets, private data subnets. VPC endpoints for ECR (api and dkr), S3 gateway, CloudWatch Logs, and Secrets Manager. No NAT gateway, since the application makes no outbound internet calls. Revisit when the payment provider adapter is added, because it will need outbound access.
- RDS for PostgreSQL 18, Multi-AZ instance, KMS encryption, automated backups, deletion protection, final snapshot, `sslmode=verify-full`. Mode may change after the Phase 0 RPO/RTO decision.
- Session store: ElastiCache Serverless for Valkey, TLS enforced. Fallback is Spring Session JDBC.
- Secrets Manager: separate runtime and migration database secrets, with alternating-user rotation.
- If Phase 0 chose DR: replicate backups to the DR Region with its own KMS key.

**Exit:** a staging restore test succeeds from automated backup. Security groups allow only ALB to tasks, tasks to RDS (5432), and tasks to Valkey (6379).

### Phase 3: Application prerequisites

Each item gets a specification, plan, and tasks before code. These are the items already listed in the proposal. Order matters.

1. Container image: multi-stage build, Temurin 25 JRE, non-root user, multi-architecture (ARM64 for Graviton), `mvnw` build.
2. Trusted proxy headers and a review of how the rate limiters derive the client key.
3. Liveness endpoint that does not query the database, used for the ALB and container health check. `/api/v1/health` stays as a readiness signal.
4. Spring Session with Valkey, and serializable guest-basket objects.
5. Graceful shutdown settings, and a migrate-only run mode for the Flyway task.
6. Production payment gateway adapter. Mock stays for non-production only, enforced by profile.
7. DPDP features: privacy notice, consent capture, data export and erasure, retention, grievance contact. Scope depends on counsel.
8. Log and audit review for personal data in logs.

**Exit:** each specification is approved. Existing Maven and frontend suites pass. Each new behavior has its own tests (Principle III).

### Phase 4: Compute and release path

- ECR with immutable tags and scan on push.
- ECS on Fargate (Graviton), at least two tasks across AZs, task and execution roles separated, read-only root filesystem, writable `/tmp`.
- Internal ALB, health check on the liveness endpoint, deregistration delay aligned with `stopTimeout` and graceful shutdown.
- Deployment circuit breaker with automatic rollback. Health-check grace period longer than measured start-up time.
- Target-tracking auto scaling on `ALBRequestCountPerTarget` and CPU.
- One-off ECS migration task using the migration role, run before each service update. Migrations follow expand/contract because two versions overlap during rollout.
- Pipeline order: `mvnw verify`, `npm test`, image build, scan, staging deploy, migration task, Playwright e2e, manual approval, production.

**Exit:** staging serves the API behind the internal ALB. A deliberately failing release rolls back automatically. Killing one task and one AZ's tasks causes no sustained errors.

### Phase 5: Edge and storefront

- S3 bucket for the React build with Origin Access Control. Hashed assets cached as immutable, `index.html` not cached.
- CloudFront with the default domain, behaviours `/*` to S3 and `/api/*` to the VPC origin, no edge caching for `/api/*`. Viewer HTTPS only.
- AWS WAF: managed rule groups, a blanket rate rule, stricter rate rules on login, register, and coupon paths. Start in count mode, review sampled requests, then block.
- Verify session cookies (`Secure`, `SameSite=Lax`) and CSRF behave on the CloudFront domain.

**Exit:** the e2e suite passes against the staging CloudFront URL. WAF rules are in block mode with no false positives in the e2e run.

### Phase 6: Observability and security hardening

- Structured logs to CloudWatch Logs with explicit retention (provisionally 1 year for security-relevant logs, pending counsel). Archive older logs to S3.
- Alarms: 5xx rate, target response time, task count, RDS CPU, connections, free storage, replica or failover events, Valkey errors, WAF block spikes. Route to a named on-call owner.
- Synthetic canary through CloudFront on the liveness path.
- Dashboard per tier. Cost anomaly detection.
- Incident runbook for breach handling (72-hour report path, notification contacts), rehearsed once.

**Exit:** every alarm has an owner and a runbook entry. A test alarm reaches the owner.

### Phase 7: Production readiness and launch

- Load test to the Phase 0 traffic estimate. Size Hikari pools so tasks multiplied by pool size stays below database `max_connections`.
- Failure drills: RDS failover (expect 60 to 120 seconds, application recovers without restart), task loss, AZ loss, Valkey loss (users sign in again), secret rotation.
- Restore drill from backup, and DR drill matching the chosen RPO/RTO option.
- Security review: IAM Access Analyzer findings, Security Hub findings, container scan results, WAF review.
- Well-Architected Tool review across all six pillars. Record high-risk items and their owners.
- Launch checklist: real payment gateway live, DPDP features live, no mock gateway in the production profile, Swagger disabled, budgets and alarms active.
- Production deploy by the pipeline, followed by a smoke test and a watch period.

**Exit:** no open high-risk Well-Architected finding without an accepted owner and date. The launch checklist is complete.

## Verification and rollback

| Concern | Evidence required | Rollback |
|---|---|---|
| Infrastructure change | `cdk diff` reviewed, `cdk-nag` clean | Redeploy previous CDK commit. Stateful resources use retain policies. |
| Application release | Pipeline green, staging e2e green | ECS circuit breaker, or redeploy previous image tag. |
| Database migration | Expand/contract, tested on a restored staging copy | Restore to point in time. Never edit applied migrations. |
| WAF rule change | Count mode first, sampled-request review | Switch rule to count. |
| Edge change | Staging distribution first | Revert CloudFront configuration through CDK. |

Per constitution Principle III, a phase counts as verified only when its exit criterion was exercised, and the command or drill and its result are recorded here. Unrun checks are listed as not run.

## Main risks

| Risk | Impact | Mitigation |
|---|---|---|
| Payment adapter not ready | Cannot launch | Start the provider decision in Phase 0. The `PaymentGateway` port already isolates it. |
| Outbound access needed by the payment adapter | Contradicts the no-NAT design | Add a NAT gateway or a provider PrivateLink option after the provider is chosen. Re-cost. |
| Session migration to Valkey changes cookie and serialization behavior | Login or cart regressions | Specification with explicit regression tests on F-002, F-004 behaviors. |
| No domain | HTTP origin hop, `cloudfront.net` URL, possible provider objection | Register a domain before public launch. |
| DPDP details unverified | Missing controls, or over-building | Counsel review in Phase 0. |
| `ap-south-2` disabled | DR design cannot start | Decision in Phase 0. |
| Single AWS account today | Weak blast-radius isolation | Phase 1 account structure. |

## Open items

- All Phase 0 decisions.
- Whether Mumbai to Hyderabad RDS backup replication works. Check after enabling `ap-south-2`.
- Aurora PostgreSQL 18 Global Database support, relevant only if RPO/RTO option C is chosen.
- Fargate and RDS sizing and the monthly cost estimate. Neither was calculated, because traffic and budget are unknown.

## Validation

- Documentation only. No AWS resources were created or changed. No application tests, `cdk synth`, or deployment were run.
- The AWS facts in the verification table came from read-only AWS CLI calls on 2026-12-15 against account `808025931409`.
- Local Markdown links in this file were checked (see the final report for the result).
