#!/usr/bin/env python3
"""CDK entry point. Example: cdk synth -c environment=staging

Synthesis needs no AWS credentials. Deploying is a separate, approved step.
"""

from __future__ import annotations

import os

import aws_cdk as cdk

from bookworm_infra.app_factory import build_app

# The CDK CLI passes -c values through this environment variable as JSON.
_context = {}
raw = os.environ.get("CDK_CONTEXT_JSON")
if raw:
    import json

    _context = json.loads(raw)

app = build_app(_context, dict(os.environ))
app.synth()
