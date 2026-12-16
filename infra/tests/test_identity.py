"""US4: FR-011 and SC-004."""

from __future__ import annotations

from .conftest import resources_of

HOST = "token.actions.githubusercontent.com"


def _role(templates) -> dict:
    roles = resources_of(templates["identity"], "AWS::IAM::Role")
    assert len(roles) == 1
    return next(iter(roles.values()))


def test_trust_is_limited_to_one_repository_and_branch(templates):
    statements = _role(templates)["Properties"]["AssumeRolePolicyDocument"]["Statement"]
    assert len(statements) == 1
    statement = statements[0]
    assert statement["Action"] == "sts:AssumeRoleWithWebIdentity"
    equals = statement["Condition"]["StringEquals"]
    assert equals[f"{HOST}:aud"] == "sts.amazonaws.com"
    subject = equals[f"{HOST}:sub"]
    assert subject == "repo:rav17/bookworm-bookstore:ref:refs/heads/main"
    assert "*" not in subject
    assert "StringLike" not in statement["Condition"], "A pattern match would widen the trust"


def test_role_can_only_assume_cdk_bootstrap_roles(templates):
    policies = resources_of(templates["identity"], "AWS::IAM::Policy")
    assert len(policies) == 1
    statements = next(iter(policies.values()))["Properties"]["PolicyDocument"]["Statement"]
    assert len(statements) == 1
    assert statements[0]["Action"] == "sts:AssumeRole"
    resource = str(statements[0]["Resource"])
    assert "role/cdk-hnb659fds-" in resource


def test_session_is_short_lived(templates):
    assert _role(templates)["Properties"]["MaxSessionDuration"] == 3600


def test_no_static_cloud_keys_or_users_are_created(templates):
    for stack_name, template in templates.items():
        for resource_type in ("AWS::IAM::AccessKey", "AWS::IAM::User"):
            assert not resources_of(template, resource_type), f"{stack_name} creates {resource_type}"


def test_github_oidc_provider_is_created_with_the_sts_audience(templates):
    providers = resources_of(templates["identity"], "AWS::IAM::OIDCProvider")
    assert len(providers) == 1
    props = next(iter(providers.values()))["Properties"]
    assert props["Url"] == f"https://{HOST}"
    assert props["ClientIdList"] == ["sts.amazonaws.com"]
