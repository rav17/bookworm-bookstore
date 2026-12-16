# Proposed AWS deployment: Well-Architected revision

## Status and scope

**Status:** Draft proposal, awaiting user review. Not accepted, not implemented, not current state.

This document extends the accepted [AWS deployment proposal](./index.md). It does not replace it, and it does not change the accepted `aws-deployment.drawio` or `logical-operational-model.drawio` views. Differences from the accepted proposal are listed in [Changes from the accepted proposal](#changes-from-the-accepted-proposal).

It covers the Spring Boot backend, PostgreSQL, and the React storefront (the accepted proposal excluded the storefront). No AWS resources, infrastructure code, application code, or deployment are authorized by this document. Under constitution Principle I, every application change in [Application prerequisites](#application-prerequisites) needs its own specification first.

The sequenced delivery plan is in the [deployment plan](./deployment-plan.md). Facts checked read-only against AWS on 2026-12-15:

- PostgreSQL 18.1 to 18.7 are available in `ap-south-1`. This resolves the open item on engine availability for RDS in Mumbai.
- `ap-south-2` is not opted in for the account. Disaster recovery there needs the Region enabled first.
- `MockPaymentGateway` (lines 30 to 130 read) is fully in-memory and token-driven, so it is non-production only.

## Recorded decisions

| Topic | Decision (from the user) | Effect on this design |
|---|---|---|
| Region | `ap-south-1` (Mumbai) | Primary Region. Disaster-recovery Region proposed as `ap-south-2` (Hyderabad), keeping data in India. |
| Environment | Production deployment | The mock payment gateway is a launch blocker. WAF, backups, multi-AZ, alarms, and a disaster-recovery plan are required. |
| Domain | None | CloudFront default domain only. No ACM viewer certificate, no Route 53. See [No custom domain](#no-custom-domain). |
| Data protection | In scope | See [Data protection](#data-protection-india-dpdp-act). |
| RPO / RTO | In progress | Options and what each changes are in [RPO and RTO options](#rpo-and-rto-options). The design does not depend on the choice until the database mode and DR approach are fixed. |

## Evidence from the repository

| Finding | Source | Consequence |
|---|---|---|
| Servlet sessions and guest baskets are process-local. Horizontal deployment needs a shared session store and a reviewed cookie/proxy policy. | `specs/002-member-access/data-model.md`, `CartService`, `GuestBasketStore` | Blocks running two or more tasks until fixed. |
| The API requires same-origin unsafe requests. The session cookie is `SameSite=Lax`, `Secure`, with CSRF (`csrf.spa()`). | `application.yml`, `SecurityConfig`, comment in `frontend/vite.config.ts` | The SPA and API must share one origin. |
| Authentication and coupon rate limiters are per-process Caffeine caches. | `AuthenticationRateLimitConfiguration`, `CouponAttemptRateLimiter` | The effective limit grows with task count. Add edge rate limiting. |
| Three scheduled jobs run in every instance and claim rows with `FOR UPDATE SKIP LOCKED`. Each has an `enabled` flag. | `OrderExpiryJob`, `PaymentReconciliationJob`, `PaymentOrderRefundJob` | Safe with several tasks. A separate worker service is possible later. |
| `MockPaymentGateway` keeps payment and refund state in per-instance `ConcurrentHashMap`s. | `MockPaymentGateway.java` (lines 30 to 130 read; fully in-memory) | Correct only on one instance, and not a real payment. Production needs a real gateway adapter. |
| `/api/v1/health` returns 503 when the database is unreachable (2 s cache). | `docs/runbook.md` section 4 | Unsuitable as the ALB/ECS health check. A database failover could trigger replacement of every task. |
| Flyway runs at startup. Separate migration credentials are optional. | `application.yml`, runbook | Prefer a separate migration step with its own role. |
| Configuration comes from `BOOKWORM_DB_*` environment variables. Logs are ECS-format JSON on stdout. | `application.yml` | Maps directly to ECS secret injection and CloudWatch Logs. |
| The system stores member profiles, saved addresses, and order history. | F-002, F-005 specs | These are personal data under the DPDP Act. |
| No Dockerfile or deployment pipeline exists. The app makes no outbound internet calls. | repository scan | A container build is needed. Private subnets need no NAT gateway. |

## Proposed architecture

```mermaid
flowchart TB
  U[Browser] --> CF["CloudFront default domain (xxxx.cloudfront.net) + AWS WAF"]
  CF -->|"/* (default)"| S3[(S3: React build, Origin Access Control)]
  CF -->|"/api/*"| VO[CloudFront VPC origin]
  subgraph VPC["VPC in ap-south-1, 3 Availability Zones"]
    subgraph APP["Private app subnets"]
      ALB["Internal ALB, HTTP from CloudFront"]
      ECS["ECS on Fargate (Graviton), at least 2 tasks, auto scaling"]
      MIG[One-off Flyway migration task]
    end
    subgraph DATA["Private data subnets"]
      RDS[("RDS PostgreSQL 18, Multi-AZ, KMS")]
      VK[("ElastiCache Serverless Valkey: sessions")]
    end
    VPCE["VPC endpoints: ECR api and dkr, S3 gateway, CloudWatch Logs, Secrets Manager"]
  end
  VO --> ALB --> ECS
  ECS --> RDS
  ECS --> VK
  MIG --> RDS
  ECS -.-> VPCE
  SM[Secrets Manager] -.-> ECS
  SM -.-> MIG
  CW[CloudWatch logs, metrics, alarms] -.-> ECS
  RDS -. "replicated automated backups" .-> DR[("DR Region ap-south-2: backups, KMS key")]
```

This diagram is Mermaid so it can be reviewed in Markdown. A Draw.io AWS4 version needs separate approval under the architecture-diagrams workflow.

## No custom domain

CloudFront assigns a domain such as `d111111abcdef8.cloudfront.net` and serves HTTPS on it with a CloudFront-provided certificate. AWS documents that you can require HTTPS for viewers on that default domain. Consequences:

- **Viewer hop is HTTPS.** No ACM certificate in `us-east-1` and no Route 53 are needed.
- **CloudFront to internal ALB hop uses HTTP.** An HTTPS origin needs a certificate valid for a hostname you control, and public ACM certificates need a domain you own. AWS describes the VPC-origin HTTP hop as staying on the AWS private backbone. It is not encrypted at the application layer. The ALB is internal, so this is an accepted residual risk to record. A domain removes it.
- **Cookies and CORS** work on the default domain. The same-origin requirement is met because the SPA and `/api/*` share it.
- **The URL is tied to the distribution.** Recreating the distribution changes the URL. A production store with a `cloudfront.net` address is a trust and brand problem, and payment providers may require a business website on your own domain. I did not verify the provider requirement.
- **Recommendation:** register a domain before public launch. The default domain is acceptable for staging and internal testing. Registering one adds Route 53, an ACM certificate in `us-east-1`, an ACM certificate in `ap-south-1` for the ALB, and switches the origin hop to HTTPS.

## Data protection (India DPDP Act)

**Verification status:** The points below come from secondary sources (PIB, law-firm and consultancy summaries) found by web search. I did not read the Rules text. Have counsel confirm the obligations and dates before relying on them.

| Topic | What the sources say | Design response |
|---|---|---|
| Timeline | The DPDP Rules, 2025 were notified on 13/14 November 2025 (sources differ by a day). Most obligations, including notice, security, breach intimation, and data-principal rights, apply from **13 May 2027** after a phased commencement. | Build controls into the first production release so the launch date does not depend on that deadline. |
| Breach handling | Intimation to the Data Protection Board without delay, and a detailed report within 72 hours. Affected people are also notified. | GuardDuty, CloudTrail, alarms, and a written incident runbook with a named owner. Application logs retained long enough to investigate. |
| Security safeguards | The Rules prescribe reasonable safeguards. Specific items such as the log-retention period were **not verified**. | Encryption in transit and at rest (KMS, TLS), least-privilege access, MFA for operators, logging, and tested backups. Provisionally retain CloudTrail and application logs for at least 1 year, pending counsel's confirmation. |
| Notice, consent, rights, grievance | Notice and consent, access, correction, erasure, and a grievance process. | New application features. They need a specification (consent capture, privacy notice, data export and erasure). |
| Retention and erasure | Data is retained only as long as needed. | Define retention per table. Erasure must account for backups. State that backups expire on the retention schedule rather than being edited. |
| Children's data | Special protection is required. | Decide whether under-18 sign-up is blocked. Not specified in the current system. |
| Processors | Processing by others needs a contract. | AWS and the payment provider act as processors. Record the agreements. |
| Localisation | I found no general requirement to keep all personal data in India. Payment-system data is a separate RBI rule. | Primary and DR Regions are both in India, so this holds either way. |

**Payments (RBI, secondary sources):** RBI circulars say merchants and payment aggregators must not store card data (card-on-file), and that payment-system providers must store payment-system data only in India. The merchant-side impact depends on the chosen provider. This matches the repository rule that PAN and CVV are never stored or logged. Choose a provider with hosted card fields so card data never reaches the application.

## Well-Architected mapping

### Operational excellence
- Define all infrastructure as code (AWS CDK) and check it with `cdk-nag` in CI.
- CI authenticates to AWS through GitHub OIDC. No long-lived access keys.
- Pipeline: `mvnw verify`, `npm test`, image build, ECR scan, deploy to staging, Flyway task, Playwright e2e, manual approval, production.
- ECS rolling deployments use the deployment circuit breaker with rollback. The health-check grace period must exceed Spring start-up time.
- Logs go to CloudWatch Logs with explicit retention. Alarms and a synthetic canary on the health endpoint through CloudFront.
- Run a Well-Architected Tool review before launch and a failure drill after.

### Security
- Use separate AWS accounts for dev, staging, and production under AWS Organizations.
- AWS WAF on CloudFront is **required** for production: AWS managed rule groups, a blanket rate-based rule, and stricter rate-based rules on login, register, and coupon paths.
- CloudFront VPC origin keeps the ALB and tasks private. VPC origins are supported in `ap-south-1` and `ap-south-2`. The VPC needs an internet gateway, the CloudFront managed prefix list in the security group, and the `AWSServiceRoleForCloudFrontVPCOrigin` service-linked role.
- Security group chain: ALB, then tasks on 8080, then RDS on 5432 and Valkey on 6379.
- Separate ECS task role and execution role, least privilege. Separate runtime and migration database roles with separate secrets.
- KMS encryption for RDS, S3, ECR, and secrets. Valkey Serverless enforces TLS. JDBC uses `sslmode=verify-full`.
- Containers run as non-root with a read-only root filesystem and a writable `/tmp`. ECR has immutable tags and scan on push.
- CloudTrail, GuardDuty (with ECS and RDS protection), AWS Config, and Security Hub.
- Run with a production profile only, so Swagger stays disabled (it is enabled only by the `local` profile today).
- Keep the constitution rules: no PAN/CVV stored or logged, server-side pricing and authorization, no secrets in the repository.

### Reliability
- Tasks span at least two AZs (three proposed). Target-tracking auto scaling on `ALBRequestCountPerTarget` and CPU.
- RDS Multi-AZ instance. AWS documents typical failover of 60 to 120 seconds. The application must tolerate this with connection retry. Add RDS Proxy only if connection counts or failover behaviour require it.
- Automated backups with point-in-time recovery, deletion protection, final snapshot. Restore tests on a schedule.
- Disaster recovery: replicate automated backups to `ap-south-2` with a KMS key there. Whether `ap-south-1` can replicate to `ap-south-2` is **not verified**. Check with `aws rds describe-source-regions` in the destination Region, after enabling it. The reverse direction (Hyderabad to Mumbai) is listed. If it is not paired, use scheduled snapshot copies instead.
- Multi-AZ DB clusters do not support cross-Region automated backups, which favours the Multi-AZ instance mode unless Aurora is chosen.
- Migrations use expand/contract, because old and new task versions overlap during a rolling deployment.
- Graceful shutdown: `server.shutdown=graceful`, with ECS `stopTimeout` and the ALB deregistration delay aligned.

### Performance efficiency
- CloudFront serves the SPA. Hashed assets are cached as immutable. `index.html` is not cached.
- Do not cache `/api/*` at the edge initially. Entitlement-aware catalogue reads are member-specific. Revisit once the API sets explicit `Cache-Control`.
- Starting task size is 0.5 to 1 vCPU and 1 to 2 GB. Tune from load tests.
- Size the Hikari pool so tasks multiplied by pool size stays below database `max_connections`.
- Valkey provides low-latency session reads.
- RDS for PostgreSQL 18 Multi-AZ DB clusters are listed for Mumbai. Availability of the 18.x engine for the Multi-AZ *instance* mode in Mumbai is expected (the engine is generally available) but not confirmed from a Region table. Check with `aws rds describe-db-engine-versions --engine postgres --region ap-south-1` before provisioning.

### Cost optimization
- Fargate on Graviton (ARM64). AWS documents up to 40% better price/performance than comparable x86.
- Compute Savings Plans for the steady baseline. Fargate Spot only for non-production or worker tasks, not the web tier.
- No NAT gateway. Interface endpoints are billed per AZ-hour, so compare against NAT in the AWS Pricing Calculator for `ap-south-1`.
- Non-production: one task, single-AZ database, scheduled shutdown. Production: RDS reserved instances after usage stabilises.
- Log retention, AWS Budgets alarms, cost-allocation tags. Longer log retention for DPDP raises cost, so use S3 archival for old logs.

### Sustainability
- Graviton, scale-in as well as scale-out, right-sizing with Compute Optimizer.
- S3 and log lifecycle rules. CloudFront caching reduces origin traffic.
- Region is fixed by the Mumbai decision and Indian data residency.

## RPO and RTO options

Your RPO and RTO are still being decided. Three starting options show what each changes. I am not choosing one.

| Option | Targets (illustrative) | Database | Disaster recovery | Relative cost |
|---|---|---|---|---|
| A: Backup and restore | RPO about 5 minutes, RTO hours | RDS Multi-AZ instance | Replicated backups in `ap-south-2`, rebuild from CDK and restore | Lowest |
| B: Pilot light | RPO about 5 minutes, RTO about 1 hour | RDS Multi-AZ instance | Network, ECR images, and secrets pre-created in `ap-south-2`. Database restored on demand | Moderate |
| C: Warm standby | RPO seconds to minutes, RTO about 15 minutes | Aurora PostgreSQL Global Database (PostgreSQL 18 support in this setup not verified) | Scaled-down copy running in `ap-south-2` | Highest |

Notes:
- A Multi-AZ failure inside `ap-south-1` is handled by RDS Multi-AZ failover (typically 60 to 120 seconds) in every option. The options differ only for loss of the whole Region.
- RPO for point-in-time restore is bounded by the transaction-log upload interval (often quoted as about 5 minutes). Confirm this for your configuration.
- Whatever option is chosen, the application must also tolerate task and session loss. The session store (Valkey) is rebuilt empty after a Region failover, so users sign in again.
- **Decision needed before:** fixing the database engine mode (instance versus Aurora) and the DR design.

## Decisions and alternatives

| Decision | Proposed | Alternative and trigger to switch |
|---|---|---|
| Compute | ECS on Fargate | EKS, only if Kubernetes tooling is required. |
| Database | RDS for PostgreSQL 18, Multi-AZ instance | Aurora PostgreSQL 18 for faster failover, read scaling, and Global Database (needed for RPO/RTO option C). Multi-AZ DB cluster for lower write latency, but no storage autoscaling or cross-Region backups. |
| Session store | ElastiCache Serverless Valkey with Spring Session | Spring Session JDBC on RDS: no new service, lower cost, adds write load to the database. |
| Ingress | CloudFront VPC origin to internal ALB, HTTP on the origin hop | HTTPS on the origin hop once a domain exists. Public ALB with prefix-list security group and secret header is a fallback only. |
| Migrations | One-off ECS task using the migration role | Startup Flyway. Needs DDL rights on the runtime role, and a failed migration blocks every new task. |
| Scheduled jobs | Run in all tasks (relies on `SKIP LOCKED`) | Separate worker service using the existing `enabled` flags. |
| Secret rotation | Alternating-user rotation plus forced new deployment | Single-user rotation causes failures, because ECS injects secrets only at task start. |
| Payments | Real provider with hosted card fields, behind the existing `PaymentGateway` port | The mock stays for non-production only. |

## Application prerequisites

Each item needs a specification before implementation. None has been started.

1. Spring Session with Valkey. Guest-basket and other session objects must be serializable.
2. Trust proxy headers (`forward-headers-strategy`) so the app sees HTTPS and the real client IP behind CloudFront and the ALB. Check how the rate-limit filter derives its client key.
3. A liveness endpoint that does not query the database, for the ALB and container health check.
4. A container image: multi-stage Dockerfile with Temurin 25 JRE and a non-root user, or a buildpack image. Multi-architecture for Graviton.
5. Graceful shutdown settings and a migrate-only run mode (or a Flyway CLI image).
6. A production payment gateway adapter replacing the in-memory mock. Required for production launch.
7. Optional: move rate limiting to the shared store. WAF covers the gap at first.
8. DPDP features: privacy notice and consent capture, data export and erasure for members, a retention policy, and a grievance contact. Counsel to confirm scope.
9. A decision on minimum age for sign-up.
10. Log and audit review: confirm no personal data (email, address, phone) leaks into logs beyond what is needed.

## Phased delivery (proposed)

1. Decisions: RPO/RTO, payment provider, domain, budget, counsel review of DPDP scope.
2. Foundation: accounts, VPC, endpoints, KMS, logging, CloudTrail, GuardDuty.
3. Data: RDS, Valkey, secrets, backups, DR backup replication.
4. Application prerequisites, each through the specification workflow.
5. Pipeline: image build, ECR, staging deployment, migration task, e2e tests.
6. Edge: S3, CloudFront default domain, WAF. Add the domain, Route 53, and ACM when available.
7. Hardening: load test, failover drill, restore test, DR exercise, Well-Architected review, alarm tuning, incident runbook rehearsal.

## Changes from the accepted proposal

| Area | Accepted proposal | This revision |
|---|---|---|
| Storefront | Excluded | S3 + CloudFront, same origin as the API |
| ALB | Public subnets | Internal, reached through a CloudFront VPC origin |
| Region | Unspecified | `ap-south-1`, DR in `ap-south-2` |
| Session store | Unresolved (Valkey a candidate) | Valkey Serverless proposed, JDBC as alternative |
| WAF | Optional | Required for production, with rate-based rules |
| Route 53 / ACM | Not selected / conditional | Not used until a domain exists |
| Egress | NAT or VPC endpoints undecided | VPC endpoints, no NAT |
| Migrations | Open | One-off task with a separate role |
| Health check | Not addressed | Separate liveness endpoint required |
| Payments | Not addressed | Mock gateway blocked from production |
| Data protection | Not addressed | DPDP controls and application features |

## Open decisions

- RPO and RTO (in progress). Decides the database mode and DR approach.
- Payment provider.
- Custom domain. Production without one is possible but not recommended.
- Counsel confirmation of DPDP obligations, the log-retention period, and whether the store processes children's data.
- Expected traffic and monthly budget.
- Whether `ap-south-1` can replicate automated RDS backups to `ap-south-2`.
- Multi-AZ instance mode for PostgreSQL 18.x in Mumbai: engine versions 18.1 to 18.7 exist there. Confirm Multi-AZ at provisioning.
- AWS account structure and who owns incident response and breach notification.
- Enabling `ap-south-2` (currently not opted in) if DR goes to Hyderabad.

## References

- [Well-Architected pillars](https://docs.aws.amazon.com/wellarchitected/latest/framework/definitions.html)
- [CloudFront VPC origins](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-vpc-origins.html) (includes the supported Regions) and [protecting your origin](https://docs.aws.amazon.com/whitepapers/latest/aws-best-practices-ddos-resiliency/protecting-your-origin-bp1-bp5.html)
- [HTTPS between viewers and CloudFront, default domain](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/using-https-viewers-to-cloudfront.html)
- [Restricting access to an ALB](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/restrict-access-to-load-balancer.html) (HTTPS origin needs a matching certificate)
- [CloudFront VPC origin HTTP and HTTPS modes](https://aws.amazon.com/blogs/networking-and-content-delivery/private-ai-agent-with-websocket-streaming-over-cloudfront-vpc-origins-and-the-next-generation-of-opensearch-serverless-for-knowledge-retrieval/)
- [CloudFront for e-commerce](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/ecommerce-marketplace-distribution.html)
- [RDS Multi-AZ instance failover](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/Concepts.MultiAZ.Failover.html), [Multi-AZ DB clusters](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/multi-az-db-clusters-concepts.html), their [limitations](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/multi-az-db-clusters-concepts.Limitations.html), and the [Region and engine table](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/Concepts.RDS_Fea_Regions_DB-eng.Feature.MultiAZDBClusters.html)
- [Replicating RDS automated backups to another Region](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/AutomatedBackups.Replicating.Enable.html)
- [RDS for PostgreSQL 18](https://aws.amazon.com/about-aws/whats-new/2025/11/amazon-rds-postgresql-major-version-18/) and [Aurora PostgreSQL 18](https://aws.amazon.com/about-aws/whats-new/2026/06/amazon-aurora-postgresql-major-version-18/)
- [ECS secrets from Secrets Manager](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/secrets-envvar-secrets-manager.html)
- [ECS load balancer health checks](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/load-balancer-healthcheck.html) and [ECS VPC endpoints](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/vpc-endpoints.html)
- [AWS WAF rate-based rules](https://docs.aws.amazon.com/whitepapers/latest/aws-best-practices-ddos-resiliency/aws-waf-rate-based-rules.html)
- [Fargate pricing options](https://aws.amazon.com/fargate/faqs/) and [ECS pricing](https://aws.amazon.com/ecs/pricing/)
- [Spring Boot with ElastiCache](https://aws.amazon.com/blogs/database/integrate-your-spring-boot-application-with-amazon-elasticache/)
- [RDS Proxy best practices](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/rds-proxy-best-practices.workload-considerations.html)
- DPDP Rules, 2025 (secondary sources, not primary text): [PIB summary](https://static.pib.gov.in/WriteReadData/specificdocs/documents/2025/nov/doc20251117695301.pdf), [Digio rule-by-rule summary](https://www.digio.in/blog/the-dpdp-rules-2025-explained-rule-by-rule/), [breach notification summary](https://atblegal.com/blog/dpdp-act-breach-notification-india/)
- RBI card-data circular (secondary copy): [RBI/2021-2022/142](https://regeye.s3.ap-south-1.amazonaws.com/rbi/circular/RBI_2021_2022_142CO_DPSS_POLC_No_S_1211_02_14_003_2021_22.pdf)

## Validation

- Documentation only. No AWS validation, infrastructure synthesis, application tests, or deployment were run.
- AWS claims come from the AWS documentation pages above. Repository claims come from the files named in the evidence table.
- Verified in AWS documentation: PostgreSQL 18 Multi-AZ DB clusters are listed for Asia Pacific (Mumbai) and Hyderabad. CloudFront VPC origins are supported in `ap-south-1` and `ap-south-2`. RDS, ElastiCache, and Fargate exist in `ap-south-1` and `ap-south-2`.
- Not verified: Mumbai-to-Hyderabad backup replication pairing, PostgreSQL 18.x for Multi-AZ instances in Mumbai, Aurora Global Database support for PostgreSQL 18, and the DPDP and RBI details (secondary sources only).
- A delegated research task for the DPDP details was cancelled. The DPDP and RBI points come from my own web searches, and I did not open the primary texts.
- The Mermaid diagram was not rendered in a viewer.
- Local Markdown links were not checked. The only relative link is to `./index.md`.
