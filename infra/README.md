# Book Worm AWS infrastructure (CDK, Python)

Implements [specs/013-aws-infrastructure](../specs/013-aws-infrastructure/spec.md): the account baseline,
private network, data tier and CI identity. It is **proposed and not deployed**. Nothing in this folder has
been applied to an AWS account. Deploying needs separate, explicit approval (spec FR-003, tasks T015, T021, T026).

## Stacks

| Stack | Contents | Spec |
|---|---|---|
| `bookworm-<env>-baseline` | Five KMS keys, encrypted log bucket, CloudTrail, Config, GuardDuty, Security Hub, budget | FR-004 to FR-006 |
| `bookworm-<env>-network` | VPC over 3 AZs, public/app/data tiers, no NAT, endpoints, security groups, flow logs | FR-007 |
| `bookworm-<env>-data` | PostgreSQL 18 Multi-AZ, Valkey session store, three secrets with rotation | FR-008 to FR-010 |
| `bookworm-<env>-identity` | GitHub OIDC provider and the CI deploy role | FR-011 |

Stateful resources have termination protection and retain or snapshot on delete (FR-012).

## Setup

Requires Python 3.11 and Node.js. The CDK CLI is pinned in `package.json` because it must be at least as new
as `aws-cdk-lib` (CLI 2.1142.0 could not read what library 2.279.0 produces).

```powershell
cd infra
python -m venv .venv
.\.venv\Scripts\python -m pip install -r requirements-dev.txt
npm ci
```

## Check

```powershell
.\.venv\Scripts\python -m pytest -q          # 50 tests, no AWS credentials needed
npx cdk synth -c environment=staging --quiet  # cdk-nag runs here and fails on unacknowledged findings
.\.venv\Scripts\python -m pip_audit -r requirements.txt
npm audit
```

On Windows, the jsii Node process may print `ENOTEMPTY ... jsii-kernel` when it exits. That is a temp-directory
cleanup race after the results are written, and it does not change the test outcome.

## Settings

Pass with `-c key=value`. Defaults are in `bookworm_infra/config.py`. Account and Region are never in source.
The account comes from `CDK_DEFAULT_ACCOUNT`, which the CDK CLI sets from your credentials.

| Key | Default | Note |
|---|---|---|
| `environment` | `staging` | `production` is refused unless `approve_production=true` (FR-003) |
| `budget_email` | placeholder | Synth warns until set. Needed before any deploy |
| `budget_usd` | 100 | Placeholder. The real budget is undecided |
| `owner` | `platform-team` | Cost-allocation tag |
| `backup_retention_days` | 7 | Assumes RPO/RTO option A. Revisit after that decision |
| `log_retention_days` | 365 | Provisional, pending counsel. Minimum 365 |
| `enable_guardduty`, `enable_config`, `enable_security_hub` | true | Set false if the account already has that service in the Region, or the deploy conflicts |
| `github_oidc_provider_arn` | none | Set if the account already has the GitHub OIDC provider |
| `enable_session_cache` | true | Provisioned but unused until the application session change is approved |

## Suppressing a policy finding

Call `bookworm_infra.nag.acknowledge(construct, rule_id, reason)`. It rejects a missing or short reason, and a
test fails if any other file calls the CDK acknowledge API. Each current suppression is explained at its call site.

## Deploy order (gated, not yet approved)

1. Fill in `budget_email`, confirm account and Region, run `cdk bootstrap` once per account/Region.
2. `cdk diff` for the stack, review for replacements of stateful resources, record the diff.
3. After approval: `baseline`, then `network`, then `data`, then `identity`.
4. Run the database role bootstrap below.
5. Live checks (T022 to T024): non-TLS connection refused, no public route to the data tier, runtime user
   cannot create objects, restore drill.

Roll back an infrastructure change by redeploying the previous commit. Never delete a data stack to roll back:
the database has deletion protection, and a snapshot is taken if it is ever removed.

## Database role bootstrap

CDK cannot run SQL. After the data stack is deployed, a person runs `sql/bootstrap_roles.sql` once per environment
as the admin user. It creates the owner and data-only group roles, and the two login users whose passwords match
the runtime and migration secrets. Read the passwords from Secrets Manager into shell variables without echoing them.

## Restore drill (FR-013)

1. In staging, load a small known data set.
2. Restore to a new instance at a recent point in time with the AWS CLI (`restore-db-instance-to-point-in-time`).
3. Connect over TLS, compare schema and a non-empty row count against the source, and record the elapsed time.
4. Delete the restored instance. A drill against an empty source must be treated as a failure.

## Secret rotation

All three secrets rotate every 30 days. The two application secrets use the alternating-user scheme (the hosted
multi-user function keeps a `_clone` user), so a running application never holds a password that was just
invalidated. ECS injects secrets only when a task starts, so the later compute increment must force a new
deployment after rotation.
