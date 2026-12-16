"""Shared fixtures. The app is synthesized once per test session with no AWS credentials."""

from __future__ import annotations

import json
import tempfile

import pytest
from aws_cdk import Stack
from aws_cdk.assertions import Template

from bookworm_infra.app_factory import build_app

PREFIX = "bookworm-staging"
STACK_NAMES = ("baseline", "network", "data", "identity")


@pytest.fixture(scope="session")
def app():
    outdir = tempfile.mkdtemp(prefix="bookworm-infra-test-")
    # environ={} proves synthesis does not depend on any AWS variable or credential (SC-001).
    built = build_app({"environment": "staging"}, {}, outdir=outdir)
    built.synth()  # cdk-nag runs here. Any unacknowledged finding raises.
    return built


@pytest.fixture(scope="session")
def stacks(app) -> dict[str, Stack]:
    return {name: app.node.find_child(f"{PREFIX}-{name}") for name in STACK_NAMES}


@pytest.fixture(scope="session")
def templates(stacks) -> dict[str, dict]:
    return {name: Template.from_stack(stack).to_json() for name, stack in stacks.items()}


def resources_of(template: dict, resource_type: str) -> dict[str, dict]:
    return {
        logical_id: body
        for logical_id, body in template.get("Resources", {}).items()
        if body["Type"] == resource_type
    }


def logical_id(value) -> str:
    """Logical id behind a Ref or Fn::GetAtt, to compare which resource a rule points at."""
    if isinstance(value, dict):
        if "Ref" in value:
            return value["Ref"]
        if "Fn::GetAtt" in value:
            return value["Fn::GetAtt"][0]
    return json.dumps(value, sort_keys=True)
