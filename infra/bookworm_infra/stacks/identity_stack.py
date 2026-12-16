"""Keyless CI deployment identity (US4: FR-011).

GitHub Actions exchanges its OIDC token for short-lived credentials. The role can be
assumed only from one repository and one branch, and it can do nothing except assume
the CDK bootstrap roles, which carry the real deployment permissions.
"""

from __future__ import annotations

from aws_cdk import CfnOutput, Duration, Stack, aws_iam as iam
from constructs import Construct

from ..config import EnvironmentConfig
from ..nag import acknowledge

GITHUB_OIDC_HOST = "token.actions.githubusercontent.com"


class IdentityStack(Stack):
    def __init__(self, scope: Construct, construct_id: str, *, cfg: EnvironmentConfig, **kwargs) -> None:
        super().__init__(scope, construct_id, **kwargs)
        self.cfg = cfg

        if cfg.existing_github_oidc_provider_arn:
            provider_arn = cfg.existing_github_oidc_provider_arn
        else:
            # An account can hold only one provider per URL. Pass github_oidc_provider_arn
            # when one already exists.
            provider_arn = iam.OidcProviderNative(
                self,
                "GithubOidc",
                url=f"https://{GITHUB_OIDC_HOST}",
                client_ids=["sts.amazonaws.com"],
            ).oidc_provider_arn

        self.deploy_role = iam.Role(
            self,
            "CiDeployRole",
            role_name=f"{cfg.prefix}-ci-deploy",
            description="Assumed by GitHub Actions on the approved branch only",
            max_session_duration=Duration.hours(1),
            assumed_by=iam.WebIdentityPrincipal(
                provider_arn,
                conditions={
                    "StringEquals": {
                        f"{GITHUB_OIDC_HOST}:aud": "sts.amazonaws.com",
                        f"{GITHUB_OIDC_HOST}:sub": f"repo:{cfg.github_repo}:ref:refs/heads/{cfg.github_branch}",
                    }
                },
            ),
        )
        # Only the CDK bootstrap roles (deploy, file and image publishing, lookup).
        self.deploy_role.add_to_policy(
            iam.PolicyStatement(
                sid="AssumeCdkBootstrapRoles",
                actions=["sts:AssumeRole"],
                resources=[f"arn:{self.partition}:iam::{self.account}:role/cdk-{cfg.cdk_qualifier}-*-role-{self.account}-{self.region}"],
            )
        )
        acknowledge(
            self.deploy_role,
            "AwsSolutions-IAM5",
            "The wildcard is only the purpose segment of the CDK bootstrap role names "
            "(deploy, file-publishing, image-publishing, lookup) in this account and Region.",
        )
        CfnOutput(self, "CiDeployRoleArn", value=self.deploy_role.role_arn)
