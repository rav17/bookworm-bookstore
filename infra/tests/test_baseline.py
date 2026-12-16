"""US2: FR-004, FR-005, FR-006 and SC-003."""

from __future__ import annotations

from bookworm_infra.tags import REQUIRED_TAG_KEYS

from .conftest import resources_of


def test_five_customer_managed_keys_with_rotation_and_retention(templates):
    keys = resources_of(templates["baseline"], "AWS::KMS::Key")
    assert len(keys) == 5  # database, secrets, logs, storage, images
    for body in keys.values():
        assert body["Properties"]["EnableKeyRotation"] is True
        assert body["DeletionPolicy"] == "Retain"
    aliases = {b["Properties"]["AliasName"] for b in resources_of(templates["baseline"], "AWS::KMS::Alias").values()}
    assert aliases == {
        f"alias/bookworm-staging-{purpose}" for purpose in ("database", "secrets", "logs", "storage", "images")
    }


def test_log_bucket_is_encrypted_private_tls_only_and_retained(templates):
    buckets = resources_of(templates["baseline"], "AWS::S3::Bucket")
    assert len(buckets) == 1
    bucket = next(iter(buckets.values()))
    props = bucket["Properties"]
    rule = props["BucketEncryption"]["ServerSideEncryptionConfiguration"][0]
    assert rule["ServerSideEncryptionByDefault"]["SSEAlgorithm"] == "aws:kms"
    assert all(props["PublicAccessBlockConfiguration"][k] is True for k in (
        "BlockPublicAcls", "BlockPublicPolicy", "IgnorePublicAcls", "RestrictPublicBuckets"))
    assert props["VersioningConfiguration"]["Status"] == "Enabled"
    assert bucket["DeletionPolicy"] == "Retain"
    expiration = props["LifecycleConfiguration"]["Rules"][0]["ExpirationInDays"]
    assert expiration >= 365  # Provisional 1-year retention (FR-004).

    policies = resources_of(templates["baseline"], "AWS::S3::BucketPolicy")
    statements = [s for p in policies.values() for s in p["Properties"]["PolicyDocument"]["Statement"]]
    assert any(
        s["Effect"] == "Deny" and s.get("Condition", {}).get("Bool", {}).get("aws:SecureTransport") == "false"
        for s in statements
    ), "Bucket must deny non-TLS requests"


def test_audit_trail_is_multi_region_validated_and_encrypted(templates):
    trails = resources_of(templates["baseline"], "AWS::CloudTrail::Trail")
    assert len(trails) == 1
    props = next(iter(trails.values()))["Properties"]
    assert props["IsMultiRegionTrail"] is True
    assert props["EnableLogFileValidation"] is True
    assert props["IncludeGlobalServiceEvents"] is True
    assert "KMSKeyId" in props
    assert props["IsLogging"] is True


def test_detection_services_are_enabled(templates):
    base = templates["baseline"]
    detectors = resources_of(base, "AWS::GuardDuty::Detector")
    assert len(detectors) == 1
    assert next(iter(detectors.values()))["Properties"]["Enable"] is True
    assert len(resources_of(base, "AWS::Config::ConfigurationRecorder")) == 1
    assert len(resources_of(base, "AWS::Config::DeliveryChannel")) == 1
    assert len(resources_of(base, "AWS::SecurityHub::Hub")) == 1


def test_budget_notifies_at_four_thresholds(templates):
    budgets = resources_of(templates["baseline"], "AWS::Budgets::Budget")
    assert len(budgets) == 1
    props = next(iter(budgets.values()))["Properties"]
    assert props["Budget"]["TimeUnit"] == "MONTHLY"
    notes = props["NotificationsWithSubscribers"]
    seen = {(n["Notification"]["NotificationType"], n["Notification"]["Threshold"]) for n in notes}
    assert seen == {("ACTUAL", 50), ("ACTUAL", 80), ("ACTUAL", 100), ("FORECASTED", 100)}
    assert all(n["Subscribers"][0]["SubscriptionType"] == "EMAIL" for n in notes)


def _tag_map(properties: dict) -> dict[str, str]:
    tags = properties.get("Tags")
    if isinstance(tags, dict):
        return tags
    return {t["Key"]: t["Value"] for t in tags or []}


def test_every_resource_that_has_tags_carries_the_required_tags(templates):
    """SC-003. Checks every resource whose synthesized properties include Tags."""
    checked = 0
    missing: list[str] = []
    for stack_name, template in templates.items():
        for logical, body in template["Resources"].items():
            props = body.get("Properties", {})
            if "Tags" not in props:
                continue
            checked += 1
            tags = _tag_map(props)
            for key in REQUIRED_TAG_KEYS:
                if key not in tags:
                    missing.append(f"{stack_name}/{logical} lacks {key}")
    assert checked > 20, "Expected many tagged resources"
    assert not missing, missing


def test_core_resource_types_are_tagged(templates):
    expected = {
        "baseline": ["AWS::KMS::Key", "AWS::S3::Bucket"],
        "network": ["AWS::EC2::VPC", "AWS::EC2::SecurityGroup", "AWS::EC2::Subnet"],
        "data": ["AWS::RDS::DBInstance", "AWS::SecretsManager::Secret", "AWS::ElastiCache::ServerlessCache"],
        "identity": ["AWS::IAM::Role"],
    }
    for stack_name, types in expected.items():
        for resource_type in types:
            found = resources_of(templates[stack_name], resource_type)
            assert found, f"{stack_name} has no {resource_type}"
            for logical, body in found.items():
                tags = _tag_map(body["Properties"])
                assert {"environment", "feature", "owner"} <= set(tags), f"{stack_name}/{logical}"
                assert tags["environment"] == "staging"
                assert tags["feature"] == "013-aws-infrastructure"
