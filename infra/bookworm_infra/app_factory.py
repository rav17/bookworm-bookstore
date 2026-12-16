"""Builds the CDK app. Shared by app.py and the tests so both exercise the same code."""

from __future__ import annotations

from typing import Any, Mapping

from aws_cdk import App, Annotations, Environment

from .config import PLACEHOLDER_EMAIL, EnvironmentConfig
from .nag import enable_checks
from .stacks.baseline_stack import BaselineStack
from .stacks.data_stack import DataStack
from .stacks.identity_stack import IdentityStack
from .stacks.network_stack import NetworkStack
from .tags import apply_required_tags


def build_app(
    context: Mapping[str, Any] | None = None,
    environ: Mapping[str, str] | None = None,
    outdir: str | None = None,
) -> App:
    context = dict(context or {})
    cfg = EnvironmentConfig.from_context(context, environ)
    app = App(context=context, outdir=outdir)
    env = Environment(account=cfg.account, region=cfg.region)

    baseline = BaselineStack(app, f"{cfg.prefix}-baseline", cfg=cfg, env=env)
    network = NetworkStack(app, f"{cfg.prefix}-network", cfg=cfg, logs_key=baseline.logs_key, env=env)
    data = DataStack(
        app,
        f"{cfg.prefix}-data",
        cfg=cfg,
        vpc=network.vpc,
        data_subnets=network.data_subnets,
        db_sg=network.db_sg,
        cache_sg=network.cache_sg,
        rotation_sg=network.rotation_sg,
        database_key=baseline.database_key,
        secrets_key=baseline.secrets_key,
        env=env,
    )
    IdentityStack(app, f"{cfg.prefix}-identity", cfg=cfg, env=env)

    if cfg.has_placeholder_email:
        Annotations.of(baseline).add_warning_v2(
            "bookworm:placeholder-budget-email",
            f"budget_email is the placeholder {PLACEHOLDER_EMAIL}. Set it before deploying.",
        )

    apply_required_tags(app, cfg)
    enable_checks(app)
    data.add_stack_dependency(baseline)
    return app
