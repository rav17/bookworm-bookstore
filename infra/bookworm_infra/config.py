"""Environment settings for the Book Worm AWS infrastructure.

Nothing here calls AWS. Account and Region come from the CDK context or the
process environment, never from source (FR-001, FR-003). Availability Zones are
supplied as plain values so `cdk synth` needs no credentials.
"""

from __future__ import annotations

import os
from dataclasses import dataclass
from typing import Any, Mapping

FEATURE = "013-aws-infrastructure"
PLACEHOLDER_EMAIL = "set-budget-owner@example.invalid"
KNOWN_ENVIRONMENTS = ("staging", "production")


@dataclass(frozen=True)
class EnvironmentConfig:
    name: str
    region: str = "ap-south-1"
    account: str | None = None
    # ap-south-1 has exactly these three AZs (checked with describe-availability-zones).
    azs: tuple[str, ...] = ("ap-south-1a", "ap-south-1b", "ap-south-1c")
    owner: str = "platform-team"
    budget_email: str = PLACEHOLDER_EMAIL
    budget_usd: int = 100  # Placeholder. The real monthly budget is an open decision.
    vpc_cidr: str = "10.20.0.0/16"
    # Retention assumes RPO/RTO option A (backup and restore). Revisit after that decision.
    backup_retention_days: int = 7
    # Provisional 1-year retention for security-relevant logs, pending counsel (FR-004).
    log_retention_days: int = 365
    multi_az: bool = True
    db_instance_class: str = "t4g.medium"
    # 18.1 to 18.7 exist in ap-south-1 (describe-db-engine-versions), but the CloudFormation schema
    # bundled with aws-cdk-lib 2.279 stops at 18.6. Pinned to a value both accept. Automatic minor
    # upgrades move it forward, so expect EngineVersion drift in CloudFormation after upgrades.
    db_engine_version: str = "18.6"
    db_engine_major: str = "18"
    enable_session_cache: bool = True
    # Account-level services allow only one detector, recorder or hub per Region. Turn a
    # flag off if the account already has that service, otherwise the deploy will conflict.
    enable_guardduty: bool = True
    enable_config: bool = True
    enable_security_hub: bool = True
    github_repo: str = "rav17/bookworm-bookstore"
    github_branch: str = "main"
    existing_github_oidc_provider_arn: str | None = None
    cdk_qualifier: str = "hnb659fds"
    # Region-specific managed prefix list for the S3 gateway endpoint (describe-managed-prefix-lists).
    s3_prefix_list_id: str = "pl-78a54011"
    approve_production: bool = False

    @property
    def prefix(self) -> str:
        return f"bookworm-{self.name}"

    @property
    def has_placeholder_email(self) -> bool:
        return self.budget_email == PLACEHOLDER_EMAIL

    @classmethod
    def from_context(
        cls,
        context: Mapping[str, Any],
        environ: Mapping[str, str] | None = None,
    ) -> "EnvironmentConfig":
        environ = os.environ if environ is None else environ
        name = str(context.get("environment", "staging"))
        if name not in KNOWN_ENVIRONMENTS:
            raise ValueError(f"environment must be one of {KNOWN_ENVIRONMENTS}, got {name!r}")

        def text(key: str, default: str) -> str:
            value = context.get(key)
            return default if value is None else str(value)

        def flag(key: str, default: bool) -> bool:
            value = context.get(key)
            if value is None:
                return default
            return str(value).strip().lower() in ("1", "true", "yes")

        defaults = cls(name=name)
        azs = context.get("azs")
        config = cls(
            name=name,
            region=text("region", defaults.region),
            account=context.get("account") or environ.get("CDK_DEFAULT_ACCOUNT") or None,
            azs=tuple(str(a) for a in azs.split(",")) if isinstance(azs, str) else defaults.azs,
            owner=text("owner", defaults.owner),
            budget_email=text("budget_email", defaults.budget_email),
            budget_usd=int(text("budget_usd", str(defaults.budget_usd))),
            vpc_cidr=text("vpc_cidr", defaults.vpc_cidr),
            backup_retention_days=int(text("backup_retention_days", str(defaults.backup_retention_days))),
            log_retention_days=int(text("log_retention_days", str(defaults.log_retention_days))),
            multi_az=flag("multi_az", defaults.multi_az),
            db_instance_class=text("db_instance_class", defaults.db_instance_class),
            db_engine_version=text("db_engine_version", defaults.db_engine_version),
            enable_session_cache=flag("enable_session_cache", defaults.enable_session_cache),
            enable_guardduty=flag("enable_guardduty", defaults.enable_guardduty),
            enable_config=flag("enable_config", defaults.enable_config),
            enable_security_hub=flag("enable_security_hub", defaults.enable_security_hub),
            github_repo=text("github_repo", defaults.github_repo),
            github_branch=text("github_branch", defaults.github_branch),
            existing_github_oidc_provider_arn=context.get("github_oidc_provider_arn") or None,
            cdk_qualifier=text("cdk_qualifier", defaults.cdk_qualifier),
            s3_prefix_list_id=text("s3_prefix_list_id", defaults.s3_prefix_list_id),
            approve_production=flag("approve_production", False),
        )
        if not 1 <= config.backup_retention_days <= 35:
            raise ValueError("backup_retention_days must be between 1 and 35")
        if config.log_retention_days < 365:
            raise ValueError("log_retention_days must be at least 365 (provisional DPDP default, FR-004)")
        if len(config.azs) != 3:
            raise ValueError("exactly three Availability Zones are required (FR-007)")
        if config.name == "production" and not config.approve_production:
            raise ValueError(
                "Production resources need separate approval (FR-003). "
                "Pass -c approve_production=true only after that approval is recorded."
            )
        return config
