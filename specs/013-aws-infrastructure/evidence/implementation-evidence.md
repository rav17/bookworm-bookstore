# Implementation evidence (local only, 2026-12-15)

Nothing here was deployed. No AWS resource was created or changed. AWS was queried read-only for facts
(engine versions, Availability Zones, an S3 prefix list id, Valkey versions, instance class capabilities).

## Environment

| Item | Value |
|---|---|
| Python | 3.11.9 (venv in `infra/.venv`) |
| `aws-cdk-lib` / `constructs` / `cdk-nag` | 2.279.0 / 10.8.1 / 3.1.0 |
| CDK CLI | 2.1151.0, pinned in `infra/package.json`. The globally installed 2.1142.0 could **not** read the library's output (needs at least 2.1149.0) |
| `pytest` / `pip-audit` | 9.2.0 / 2.10.1 |

## Commands and results

| Check | Command | Result |
|---|---|---|
| Unit and policy tests (SC-001 to SC-003, SC-008) | `python -m pytest -q` in `infra/` | **50 passed**, 20.7 s |
| CLI synthesis with no credentials (SC-001) | `cdk synth -c environment=staging --quiet` with all `AWS_*` and `CDK_DEFAULT_*` variables removed and credential files pointed at nothing | Exit 0. Four templates produced |
| Policy checks catch bad code (SC-002) | `test_deliberately_insecure_database_fails_the_policy_checks` | Passes. A public, unencrypted, single-AZ database fails with RDS2 and RDS3 findings that name the resource |
| Regression guard on the real database (SC-002) | Temporarily set `publicly_accessible=True` in `data_stack.py` and ran `tests/test_data.py` | 1 failed, 10 passed. File restored and verified |
| Python dependency audit | `pip-audit -r requirements.txt` | No known vulnerabilities |
| npm dependency audit | `npm audit` | 0 vulnerabilities |
| Secret and key search (SC-004, SC-006) | Pattern scan of 23 source files and 4 synthesized templates | 2 hits, both the AWS documentation placeholder `123456789012` in `test_config.py`. No access keys, private keys, literal passwords, or `SecretString` values |
| Scope (FR-015) | `git status` | Changes only in `infra/`, `.github/workflows/infra.yml`, `specs/013-aws-infrastructure/`, and `docs/architecture/solution/proposed/aws-deployment/`. No application code or accepted view changed |

## Defects the tests found in my own first draft

- Interface endpoints default to `open=True`, which allowed the whole VPC CIDR into the endpoint security group.
  Found by the SC-008 ingress test. Fixed with `open=False`.
- `database.add_rotation_single_user()` created a dependency cycle between the network and data stacks. Replaced with
  a hosted rotation on the admin secret.
- The CloudFormation schema bundled with CDK 2.279 stops at PostgreSQL 18.6 although RDS offers 18.7. Pinned 18.6.

## Not run

| Check | Why |
|---|---|
| Any `cdk deploy`, `cdk diff` against a real stack, or live AWS validation | No deployment is approved. `cdk diff` needs a deployed baseline |
| T013 live budget delivery, T015, T021, T022, T023, T026, T027 | Need deployment |
| The CI workflow on GitHub | Not pushed. Action versions use major tags and are not pinned to commit SHAs |
| Existing backend and frontend test suites (T002, T031) | No application file changed. Not run, so no baseline was recorded |
| Rotation Lambdas, hosted-rotation key access, and the clone-user privilege behavior | Cannot be exercised without a deployed database |
| CloudFormation validation of GuardDuty feature names, Config delivery, Security Hub | CDK does not validate them. First verified at deploy |
| Review of the 87 unset CDK feature flags | Changing them alters generated resources. Needs a decision. Only the cross-stack reference flag was set |

## Open items for the user

- Review and approve the specification, plan, and tasks (T000), and answer the three clarifications.
- Set `budget_email`, confirm the GitHub repository and branch, and confirm `rav17/bookworm-bookstore` is correct.
- Decide whether to review and set the recommended CDK feature flags before the first deploy.
- `research.md` (T016) and the organization-level controls note (T014) are not written.
