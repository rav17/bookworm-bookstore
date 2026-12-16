# Approvals and assumptions (T000)

| Date | Event | What it authorizes |
|---|---|---|
| 2026-12-15 | User chose option 1: write the specification, plan, and tasks. | Draft documents only. |
| 2026-12-15 | User asked to "generate the CDK code". | Writing and testing `infra/` locally. **Not** deployment, and not an approval of the specification, plan, or tasks. |

## T000 gate: not met, proceeding on an explicit instruction

Constitution Principle V asks for approval of the specification, plan, and tasks before implementation. The user
instructed code generation directly without a recorded review of those documents, and the three clarifications are
still unanswered. T000 therefore stays **unchecked**. The code exists as a local proposal that the user can review,
change, or discard. Nothing was deployed.

## Assumptions made to proceed (all open)

1. **RPO/RTO option A** (RDS Multi-AZ instance, backup and restore). Backup retention is 7 days. If the user chooses
   Aurora or a stricter RTO, `data_stack.py` changes.
2. **Account structure unknown.** Per-account controls only. Organization-level controls (organization trail, service
   control policies) are not implemented and need the management account.
3. **No DR resources.** `ap-south-2` is disabled for the account. Nothing is created outside `ap-south-1`.
4. **Budget** is a placeholder of USD 100 per month with a placeholder email. Synthesis warns until the email is set.
5. **GitHub repository** for the CI trust is `rav17/bookworm-bookstore` on `main`, taken from this repository's git
   history. Confirm it before deploying the identity stack.
