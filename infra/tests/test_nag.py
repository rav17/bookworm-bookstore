"""US1: FR-002, SC-001, SC-002. The policy checks must pass on real code and fail on bad code."""

from __future__ import annotations

import pathlib
import re
import tempfile

import pytest
from aws_cdk import App, Stack, Validations
from aws_cdk import aws_ec2 as ec2
from aws_cdk import aws_rds as rds
from aws_cdk import aws_s3 as s3
from aws_cdk.assertions import Template
from cdk_nag import AwsSolutionsChecks

from bookworm_infra.app_factory import build_app
from bookworm_infra.nag import acknowledge

ROOT = pathlib.Path(__file__).resolve().parents[1]


def synth_template_for(context: dict, stack_key: str) -> dict:
    """Synthesize a fresh app for the given context and return one stack's template."""
    app = build_app(context, {}, outdir=tempfile.mkdtemp(prefix="bookworm-infra-variant-"))
    app.synth()
    return Template.from_stack(app.node.find_child(f"bookworm-{context['environment']}-{stack_key}")).to_json()


def test_real_app_synthesizes_without_credentials_and_without_findings(app):
    """SC-001. The session fixture already synthesized with no environment and cdk-nag enabled."""
    assert app is not None


def _insecure_database_app() -> App:
    app = App(outdir=tempfile.mkdtemp(prefix="bookworm-infra-negative-"))
    stack = Stack(app, "Negative")
    vpc = ec2.Vpc(stack, "Vpc", max_azs=2)
    rds.DatabaseInstance(
        stack,
        "Db",
        engine=rds.DatabaseInstanceEngine.postgres(version=rds.PostgresEngineVersion.VER_17),
        vpc=vpc,
        vpc_subnets=ec2.SubnetSelection(subnet_type=ec2.SubnetType.PUBLIC),
        publicly_accessible=True,
        storage_encrypted=False,
        multi_az=False,
        deletion_protection=False,
    )
    Validations.of(app).add_plugins(AwsSolutionsChecks(app))
    return app


def test_deliberately_insecure_database_fails_the_policy_checks():
    """SC-002. A public, unencrypted, single-AZ database must stop the build."""
    app = _insecure_database_app()
    with pytest.raises(Exception, match="ValidationFailed") as failure:
        app.synth()
    message = str(failure.value)
    assert "AwsSolutions-RDS2" in message  # storage not encrypted
    assert "AwsSolutions-RDS3" in message  # not Multi-AZ
    assert "Negative/Db/Resource" in message  # names the offending resource


def _bucket_app(prefix: str, with_acknowledgement: bool) -> App:
    app = App(outdir=tempfile.mkdtemp(prefix=prefix))
    stack = Stack(app, "Subject")
    bucket = s3.Bucket(
        stack,
        "Bucket",
        enforce_ssl=True,
        block_public_access=s3.BlockPublicAccess.BLOCK_ALL,
        versioned=True,
    )
    Validations.of(app).add_plugins(AwsSolutionsChecks(app))
    if with_acknowledgement:
        acknowledge(bucket, "AwsSolutions-S1", "Test bucket with no server access log destination on purpose.")
    return app


def test_acknowledging_a_finding_with_a_reason_lets_the_build_pass():
    with pytest.raises(Exception, match="ValidationFailed"):
        _bucket_app("bookworm-infra-unacked-", with_acknowledgement=False).synth()
    _bucket_app("bookworm-infra-acked-", with_acknowledgement=True).synth()  # No exception.


@pytest.mark.parametrize("reason", ["", "   ", "short", None])
def test_acknowledging_without_a_real_reason_is_rejected(reason):
    app = App()
    stack = Stack(app, "NoReason")
    with pytest.raises(ValueError, match="written reason"):
        acknowledge(stack, "AwsSolutions-S1", reason)


def test_acknowledging_without_a_rule_id_is_rejected():
    with pytest.raises(ValueError, match="rule id"):
        acknowledge(Stack(App(), "NoId"), " ", "A perfectly reasonable explanation here.")


def test_nothing_bypasses_the_acknowledge_helper():
    """FR-002. Only nag.py may call the CDK acknowledge API, so every suppression has a reason."""
    offenders = []
    for path in list(ROOT.glob("bookworm_infra/**/*.py")) + [ROOT / "app.py"]:
        if path.name == "nag.py":
            continue
        if re.search(r"\.acknowledge\w*\(", path.read_text(encoding="utf-8")):
            offenders.append(str(path.relative_to(ROOT)))
    assert not offenders, f"Use bookworm_infra.nag.acknowledge instead: {offenders}"
