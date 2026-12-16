# Proposed AWS deployment

## Status and scope

**Status:** Accepted by the user as a proposed design; not deployed or
implemented, and not accepted as current state.

The user approved a region-neutral, high-availability AWS proposal. It covers
the implemented Spring Boot backend API and its PostgreSQL dependency only.
The F-009 React storefront is implemented in the current system but remains
outside this backend/PostgreSQL-only proposal. Its AWS hosting and production
origin are unresolved, and deployment remains unauthorized. The accepted
current-state deployment-units view remains unchanged.

**F-009 scope clarification authoring approval:** The user approved updating
this decision record and the shared current-state index to record the
implemented storefront's exclusion from this backend-only proposal and its
unresolved hosting. No diagram, service choice, topology, or deployment was
authorized.

**F-009 scope clarification acceptance:** The user accepted this
decision-record and index update after reviewing its scope and validation.
This confirms only the explanatory scope/source correction; it does not select
AWS services or authorize infrastructure or deployment.

The proposal assumes at least two backend tasks across two logical Availability
Zones and a Multi-AZ database. Because the current servlet sessions are local to
one process, a shared session service and application integration are launch
prerequisites for this multi-task topology. The shared-session service is
deliberately unresolved; ElastiCache for Valkey is a candidate, not a selected
service.

**Authoring approval:** High-availability profile; region left unspecified.
Approval covered this proposed diagram and its index entry only.

**View acceptance:** The user accepted the proposed view after reviewing its
scope, validation, and unresolved decisions. This does not select the
unresolved services or authorize implementation.

**Logical operational model authoring approval:** The user approved a separate,
proposed-only AWS Logical Operational Model using the accepted proposal and
leaving region, egress, session-store, and RDS operating choices unresolved.
This does not change the current-state baseline or authorize implementation.

**Logical operational model view acceptance:** The user accepted the rendered
LOM as a proposed view after reviewing its scope, validation, and unresolved
decisions. It does not select the unresolved AWS services or authorize
implementation.

**Icon revision:** At the user's request, the accepted generic-shape diagram was
redrawn with built-in Draw.io AWS4 stencils. Its services, connectors, and
scope are unchanged. The revision adds an AWS Cloud boundary, shows Amazon ECS
as a separate icon beside the Fargate tasks, and moves IAM outside the Region
boundary because IAM is a global service. The earlier acceptance covered the
generic-shape version. After reviewing the icon revision's changes, validation
results, and open decisions, the user accepted it as the proposed view. This
acceptance does not authorize AWS resources, infrastructure code, deployment,
or commits.

## Pending revision (draft, not accepted)

Two draft documents extend this accepted proposal and await user review. They
do not change the accepted views or the sections below.

- [Well-Architected revision](./well-architected-proposal.md): adds the React
  storefront (S3 + CloudFront), `ap-south-1` with a disaster-recovery option,
  required WAF, a private ALB behind a CloudFront VPC origin, and data-protection
  controls, mapped to the six AWS Well-Architected pillars.
- [Deployment plan](./deployment-plan.md): phases 0 to 7 with exit criteria,
  verification, rollback, and risks.

Where the drafts and this page differ (for example, the storefront scope above),
this page remains the accepted record until the user accepts the drafts.

## View register

| View | Stage | Artifact | Status |
|---|---|---|---|
| AWS deployment (location and deployment-unit mapping) | 3 | [aws-deployment.drawio](./aws-deployment.drawio) | Accepted by user as proposed (AWS-icon revision); not current state |
| Logical operational model | 3 | [logical-operational-model.drawio](./logical-operational-model.drawio) | Accepted by user as proposed; not current state |
| Physical operational model | 3 | Not created | Not applicable until an AWS runtime is deployed and observed |

## Proposed service mapping

| Role | Proposed AWS service / element | Evidence and qualification |
|---|---|---|
| Network boundary | Amazon VPC, public ALB subnets, private application subnets, private database/session subnets, security groups | Proposed least-privilege network separation; CIDRs, region, and egress path remain undecided. |
| API runtime | Amazon ECS on AWS Fargate, with at least two tasks across logical AZs | Fits the existing single Spring Boot deployable unit, but container packaging and image publication are not present in the repository. |
| Image storage | Amazon ECR | Target image repository only; Dockerfile and build/publish workflow remain unimplemented. |
| Public HTTP ingress | Application Load Balancer | Candidate ingress for the existing HTTP API; TLS certificate/domain ownership remains to be decided. |
| Database | Amazon RDS for PostgreSQL, Multi-AZ | Preserves PostgreSQL as the engine. PostgreSQL 18 availability in the eventual region must be verified before implementation. Backup retention, deletion protection, sizing, and recovery objectives are open. |
| Session state | Shared session store, AWS service not selected | Required before multi-task launch. ElastiCache for Valkey is a candidate only; Spring Session integration and cookie/proxy policy require separate application design and approval. |
| Sensitive configuration | AWS Secrets Manager | For DB runtime and migration credentials. The current app config can fall back to the runtime account for Flyway; production should use a separate least-privilege migration principal. |
| Workload permissions | AWS IAM task execution and application task roles | Roles should be separate and least-privilege; exact permissions require implementation review. |
| Telemetry | Amazon CloudWatch logs, metrics, alarms, and dashboards | Supports the current structured application logs. Retention and alarm thresholds are not selected. |
| Encryption | AWS KMS-backed encryption for RDS and secrets | Proposed at-rest encryption; key type and policy are undecided. |
| TLS certificate | AWS Certificate Manager | Conditional on public HTTPS ingress; a domain and DNS ownership have not been selected. |

Route 53 is not selected because the domain is unknown; AWS WAF is optional and
requires a threat/traffic decision. There is no current requirement for S3,
email delivery, API Gateway, or static UI hosting, so none is included.

## Logical operational model

The proposed LOM maps the accepted deployment proposal into logical
locations, service roles, and the evidenced request, persistence, and session
paths. It uses two unnamed logical AZ placeholders; it does not assert a real
region, subnet CIDR, account, deployed endpoint, or live AWS resource. The
supporting-services panel describes proposed integrations; ACM and KMS are
service relationships rather than application network hops.

| Cell IDs | Mapping and evidence |
|---|---|
| `aws-cloud`, `aws-region`, `vpc` | Proposal scope only. Account, region, VPC CIDRs, and AZ names remain unspecified. |
| `public-subnets`, `alb`, `api-client`, `client-alb` | External browser/API client reaches the public ALB over HTTPS. Certificate/domain choices are conditional and open. |
| `app-subnets`, `ecs-service`, `az-a`, `az-b`, `fargate-a`, `fargate-b`, `alb-ecs` | ECS/Fargate API tasks are proposed across at least two logical AZs. The target protocol/port and exact task count are unresolved; container packaging and deployment are not implemented. |
| `data-subnets`, `rds`, `ecs-rds` | Proposed RDS for PostgreSQL Multi-AZ dependency; target engine 18 depends on regional availability. Exact RDS mode, database port, and network rules remain open. |
| `session-store`, `ecs-session` | Shared servlet-session state is required for multi-task operation; AWS service, placement, application integration, and cookie/proxy policy are not selected or implemented. |
| `aws-services`, `ecr`, `secrets-manager`, `cloudwatch`, `acm`, `kms`, `iam`, `service-policy-note` | Proposed roles: image retrieval, runtime secrets, telemetry, TLS certificate association, encryption at rest, and least-privilege task roles. None are deployed or verified in an AWS account. |
| `scope-note` | Labels the view proposed-only and lists the unresolved decisions; no AWS runtime is deployed or observed. |

The regional service names, roles, and paths derive from the accepted
[AWS deployment view](./aws-deployment.drawio), the [F-001 specification](../../../../../specs/001-platform-foundation/spec.md),
the [F-002 plan](../../../../../specs/002-member-access/plan.md), and the
[F-002 data model](../../../../../specs/002-member-access/data-model.md).
The view deliberately does not resolve private-subnet egress, the shared
session service, region/AZ names, RDS operating mode, or launch-readiness
requirements.

## Cell/source mapping

| Cell IDs | Traceability |
|---|---|
| `aws-cloud`, `aws-region`, `vpc`, `public-subnets`, `app-subnets`, `data-subnets` | User-approved AWS target and high-availability profile; account, region, and AZ names remain undecided. |
| `api-client` | The current architecture includes the implemented F-009 storefront, but this proposal treats callers as external because frontend hosting is not selected. See the [F-009 plan](../../../../../specs/009-frontend-shopping/plan.md) and [current architecture index](../../current/index.md). |
| `alb`, `ecs-scheduler`, `fargate-service`, `ecr`, `aws-services` | Proposed AWS service choices, informed by the AWS [Fargate example](https://docs.aws.amazon.com/cdk/v2/guide/ecs-example.md); current [backend build](../../../../../backend/pom.xml) has the Spring Boot Maven plugin but no container image pipeline is established. `ecs-scheduler` is an unconnected icon showing the Amazon ECS service that runs the Fargate tasks; all connectors attach to `fargate-service`. `aws-services` is the regional supporting-services panel. |
| `rds`, `data-subnets` | Existing PostgreSQL 18 technology is evidenced by the [F-001 specification](../../../../../specs/001-platform-foundation/spec.md), [backend configuration](../../../../../backend/src/main/resources/application.yml), and [Maven dependencies](../../../../../backend/pom.xml). Managed-region version availability remains open. |
| `session-store`, `fargate-session` | [F-002 plan](../../../../../specs/002-member-access/plan.md) and [data model](../../../../../specs/002-member-access/data-model.md) state that current sessions are process-local and horizontal deployment requires a shared store and reviewed cookie/proxy policy. |
| `secrets-manager`, `cloudwatch`, `iam`, `acm`, `kms`, `network-note` | Proposed controls informed by AWS [CDK best practices](https://docs.aws.amazon.com/cdk/v2/guide/best-practices.md); these are design candidates, not resources observed in an AWS account. `iam` sits inside AWS Cloud but outside the Region because IAM is global. |
| `scope-note` | User-approved authoring scope; records unresolved topology choices and explicitly labels the design proposed-only. |

## Evidence and decisions

- [Shared current-state index](../../current/index.md): accepted abstract
  deployment-unit view shows one Spring Boot process and PostgreSQL while
  intentionally omitting provider, host, and production placement.
- [F-001 specification](../../../../../specs/001-platform-foundation/spec.md):
  external configuration, PostgreSQL, security, and service requirements; no
  production AWS topology or availability target.
- [F-002 specification](../../../../../specs/002-member-access/spec.md):
  member/session security requirements; no production hosting environment.
- [F-002 plan](../../../../../specs/002-member-access/plan.md): production
  topology is undefined; current sessions and rate limiting are process-local.
- [F-002 data model](../../../../../specs/002-member-access/data-model.md):
  horizontal deployment requires shared sessions and a reviewed cookie/proxy
  policy.
- [Runbook](../../../../runbook.md): DB configuration is external, with optional
  distinct Flyway credentials.
- AWS references: [CDK best practices](https://docs.aws.amazon.com/cdk/v2/guide/best-practices.md)
  recommends least-privilege IAM, external secret management, explicit
  resource-retention choices, and monitoring; the [Fargate CDK example](https://docs.aws.amazon.com/cdk/v2/guide/ecs-example.md)
  demonstrates an ECS Fargate service with load-balancer support. AWS documents
  [Multi-AZ RDS DB cluster deployments](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/multi-az-db-clusters-concepts.html);
  the exact RDS Multi-AZ deployment mode remains undecided. These are guidance
  sources, not evidence that any AWS resource exists in this project.

## Open decisions and limitations

- AWS account and region; AZ identifiers are intentionally placeholders.
- Domain, DNS ownership, and final TLS certificate setup.
- Shared session technology and application changes required for multi-task
  sessions; current session state is process-local.
- Container build and ECR publication workflow; no Dockerfile or deployment
  pipeline is present.
- Private-subnet egress choice (NAT gateways versus VPC endpoints) and related
  cost.
- PostgreSQL 18 support in the selected region, instance sizing, backup
  retention, deletion protection, and recovery objectives.
- Flyway production credentials and the migration execution model.
- CloudWatch retention, alarms, and operational response ownership.
- Interactive Draw.io editability is not established by XML validation or PNG
  rendering alone.
- The LOM leaves its supporting service interactions descriptive rather than
  drawing each control-plane/API call as a network edge; exact permissions and
  endpoints require implementation-level design.

No infrastructure-as-code, application code, AWS account resources, or
deployment was authorized or changed.

## Validation

- Structural XML validation of the icon revision passed: 28 cells
  (22 vertices, 4 edges), unique IDs, valid parent/source/target references,
  geometry on each vertex/edge, and no embedded, remote, or local image assets.
- Compared with the accepted generic-shape version, no cell IDs were removed;
  `aws-cloud` and `ecs-scheduler` were added. The four connectors keep their
  source, target, label, and arrow semantics; only attachment points moved.
- AWS4 stencils: every `shape`, `resIcon`, and `grIcon` identifier in the file
  was confirmed against draw.io's official AWS4 sidebar source
  (`src/main/webapp/js/diagramly/sidebar/Sidebar-AWS4.js` in `jgraph/drawio`):
  `application_load_balancer`, `client`, `ecs`, `fargate`, `ecr`, `rds`,
  `secrets_manager`, `cloudwatch_2`, `certificate_manager_3`,
  `key_management_service`, `identity_and_access_management`, and the groups
  `group_aws_cloud_alt`, `group_region`, `group_vpc2`, and
  `group_security_group` (subnets). Category colors are unchanged. Only label
  placement was adjusted on right-labelled icons.
- The shared session store deliberately keeps a generic dashed shape: its AWS
  service is not selected, so no branded (for example ElastiCache) icon is used.
- Local Markdown links in this index and the shared current-state index resolve.
- The local Draw.io CLI rendered the icon revision to a PNG. Visual review found
  all stencils rendered and no clipping or overlapping labels/connectors.
- Interactive editing was not tested; successful XML parsing and PNG rendering
  do not prove interactive editability.
- No application tests, AWS validation, infrastructure synthesis, or deployment
  were run; this is a documentation-only proposal.
- Structural validation of the proposed LOM passed: 31 cells (25 vertices,
  4 edges), unique IDs, valid parent/source/target references, geometry for all
  vertices and edges, and no embedded or external image assets. Its AWS4
  service stencils reuse identifiers already verified against the official
  Draw.io AWS4 stencil source for the accepted deployment view.
- The local Draw.io CLI rendered the LOM to a PNG. Visual review found the
  request, task, database, and session paths and the supporting service roles
  legible, with no clipping or overlapping labels.
- All 99 local Markdown links across this index and the shared current-state
  index resolve. Interactive editing remains untested.
- After the F-009 scope clarification on 2026-12-11, all 438 local links in the
  shared current-state index and all 20 local links in this proposed index
  resolve. Scoped `git diff --check` passed for both indices. The accepted
  diagrams were not changed or rerendered; no application tests or AWS
  validation were run.
