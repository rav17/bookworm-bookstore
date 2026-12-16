"""FR-003, FR-004, FR-007: configuration guards."""

from __future__ import annotations

import pytest

from bookworm_infra.config import EnvironmentConfig


def test_defaults_need_no_aws_environment():
    cfg = EnvironmentConfig.from_context({}, {})
    assert cfg.name == "staging"
    assert cfg.region == "ap-south-1"
    assert cfg.account is None  # No account id in source (FR-001).
    assert len(cfg.azs) == 3


def test_account_comes_from_environment_not_source():
    cfg = EnvironmentConfig.from_context({}, {"CDK_DEFAULT_ACCOUNT": "123456789012"})
    assert cfg.account == "123456789012"


def test_production_is_refused_without_explicit_approval():
    with pytest.raises(ValueError, match="separate approval"):
        EnvironmentConfig.from_context({"environment": "production"}, {})


def test_production_allowed_once_approval_flag_is_passed():
    cfg = EnvironmentConfig.from_context({"environment": "production", "approve_production": "true"}, {})
    assert cfg.name == "production"


def test_unknown_environment_is_rejected():
    with pytest.raises(ValueError, match="environment must be one of"):
        EnvironmentConfig.from_context({"environment": "dev"}, {})


def test_three_azs_are_required():
    with pytest.raises(ValueError, match="three Availability Zones"):
        EnvironmentConfig.from_context({"azs": "ap-south-1a,ap-south-1b"}, {})


def test_log_retention_below_one_year_is_rejected():
    with pytest.raises(ValueError, match="at least 365"):
        EnvironmentConfig.from_context({"log_retention_days": "30"}, {})


@pytest.mark.parametrize("days", ["0", "36"])
def test_backup_retention_outside_rds_range_is_rejected(days):
    with pytest.raises(ValueError, match="between 1 and 35"):
        EnvironmentConfig.from_context({"backup_retention_days": days}, {})
