"""cdk-nag wiring and the only allowed way to acknowledge a finding (FR-002).

cdk-nag 3.x reports through CDK policy validation, so findings fail `cdk synth`.
Every acknowledgement must go through `acknowledge()`, which rejects an empty
reason. A test scans the source tree and fails if code calls the CDK API directly.
"""

from __future__ import annotations

from aws_cdk import Acknowledgment, Validations
from cdk_nag import AwsSolutionsChecks
from constructs import Construct, IConstruct


def enable_checks(app: Construct) -> None:
    Validations.of(app).add_plugins(AwsSolutionsChecks(app))


def acknowledge(scope: IConstruct, rule_id: str, reason: str) -> None:
    if not rule_id or not rule_id.strip():
        raise ValueError("A rule id is required to acknowledge a finding")
    if not reason or len(reason.strip()) < 15:
        raise ValueError(
            f"Acknowledging {rule_id} needs a written reason of at least 15 characters (FR-002)"
        )
    Validations.of(scope).acknowledge(Acknowledgment(id=rule_id.strip(), reason=reason.strip()))
