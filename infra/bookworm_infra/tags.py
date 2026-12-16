"""Required cost-allocation tags (FR-005)."""

from __future__ import annotations

from aws_cdk import Tags
from constructs import IConstruct

from .config import FEATURE, EnvironmentConfig

REQUIRED_TAG_KEYS = ("environment", "feature", "owner")


def required_tags(config: EnvironmentConfig) -> dict[str, str]:
    return {"environment": config.name, "feature": FEATURE, "owner": config.owner}


def apply_required_tags(scope: IConstruct, config: EnvironmentConfig) -> None:
    """Tags.of() registers a CDK Aspect, so every taggable resource below scope is tagged."""
    for key, value in required_tags(config).items():
        Tags.of(scope).add(key, value)
