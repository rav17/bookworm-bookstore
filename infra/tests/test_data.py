"""US3: FR-008, FR-009, FR-010, FR-012 and SC-006."""

from __future__ import annotations

import json
import re

from .conftest import resources_of


def _db(templates) -> dict:
    instances = resources_of(templates["data"], "AWS::RDS::DBInstance")
    assert len(instances) == 1
    return next(iter(instances.values()))


def test_database_is_private_multi_az_encrypted_and_protected(templates):
    db = _db(templates)
    props = db["Properties"]
    assert props["Engine"] == "postgres"
    assert props["EngineVersion"].startswith("18")
    assert props["MultiAZ"] is True
    assert props["StorageEncrypted"] is True
    assert "KmsKeyId" in props
    assert props["PubliclyAccessible"] is False  # A flip to True must fail CI (SC-002).
    assert props["DeletionProtection"] is True
    assert props["BackupRetentionPeriod"] == 7
    assert props["DeleteAutomatedBackups"] is False
    assert props["EnableIAMDatabaseAuthentication"] is True
    assert "DBSubnetGroupName" in props
    assert props["EnablePerformanceInsights"] is True
    assert "PerformanceInsightsKMSKeyId" in props


def test_database_is_snapshotted_not_deleted_with_its_stack(templates):
    db = _db(templates)
    assert db["DeletionPolicy"] == "Snapshot"
    assert db["UpdateReplacePolicy"] == "Snapshot"


def test_database_requires_tls(templates):
    groups = resources_of(templates["data"], "AWS::RDS::DBParameterGroup")
    assert len(groups) == 1
    props = next(iter(groups.values()))["Properties"]
    assert props["Parameters"]["rds.force_ssl"] == "1"
    assert props["Family"] == "postgres18"


def test_database_uses_only_the_database_subnets(templates, stacks):
    subnet_groups = resources_of(templates["data"], "AWS::RDS::DBSubnetGroup")
    assert len(subnet_groups) == 1
    ids = next(iter(subnet_groups.values()))["Properties"]["SubnetIds"]
    assert len(ids) == 3  # One per Availability Zone.
    assert all("dataSubnet" in json.dumps(i) for i in ids), "Database must sit in the data tier"


def test_three_secrets_use_the_secrets_key_and_generated_values(templates):
    secrets = resources_of(templates["data"], "AWS::SecretsManager::Secret")
    assert len(secrets) == 3  # admin, runtime, migration
    names = set()
    for logical, body in secrets.items():
        props = body["Properties"]
        assert "KmsKeyId" in props, logical
        assert "GenerateSecretString" in props, f"{logical} must generate its value"
        assert "SecretString" not in props, f"{logical} must not carry a literal value (SC-006)"
        names.add(props["Name"])
    assert names == {"bookworm-staging/db/admin", "bookworm-staging/db/runtime", "bookworm-staging/db/migration"}


def test_runtime_and_migration_credentials_are_separate_users(templates):
    users = set()
    for body in resources_of(templates["data"], "AWS::SecretsManager::Secret").values():
        # The template is a plain string or an Fn::Join, so search the serialized form.
        template = json.dumps(body["Properties"]["GenerateSecretString"].get("SecretStringTemplate", ""))
        users.update(re.findall(r'\\"username\\":\\"(\w+)\\"', template))
    assert users == {"bookworm_runtime", "bookworm_migration", "bookworm_admin"}


def test_every_secret_rotates_every_30_days(templates):
    schedules = resources_of(templates["data"], "AWS::SecretsManager::RotationSchedule")
    assert len(schedules) == 3
    for logical, body in schedules.items():
        props = body["Properties"]
        assert props["RotationRules"]["ScheduleExpression"] == "rate(30 days)", logical
        assert "HostedRotationLambda" in props, logical
    kinds = sorted(b["Properties"]["HostedRotationLambda"]["RotationType"] for b in schedules.values())
    assert kinds == ["PostgreSQLMultiUser", "PostgreSQLMultiUser", "PostgreSQLSingleUser"]


def test_session_store_is_valkey_encrypted_and_private(templates):
    caches = resources_of(templates["data"], "AWS::ElastiCache::ServerlessCache")
    assert len(caches) == 1
    props = next(iter(caches.values()))["Properties"]
    assert props["Engine"] == "valkey"
    assert "KmsKeyId" in props
    assert len(props["SubnetIds"]) == 3
    assert len(props["SecurityGroupIds"]) == 1


def test_outputs_contain_only_secret_identifiers(templates):
    outputs = templates["data"].get("Outputs", {})
    assert set(outputs) == {"RuntimeSecretArn", "MigrationSecretArn"}
    for body in outputs.values():
        assert "SecretString" not in json.dumps(body)


def test_data_stack_has_termination_protection(stacks):
    assert stacks["data"].termination_protection is True
    assert stacks["baseline"].termination_protection is True


def test_session_cache_can_be_switched_off():
    from .test_nag import synth_template_for

    template = synth_template_for({"environment": "staging", "enable_session_cache": "false"}, "data")
    assert not resources_of(template, "AWS::ElastiCache::ServerlessCache")
