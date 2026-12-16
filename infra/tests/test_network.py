"""US3: FR-007 and SC-008."""

from __future__ import annotations

from .conftest import logical_id, resources_of


def _sg_prefix(value) -> str:
    """AppSg, DbSg, ... derived from the logical id the rule points at."""
    lid = logical_id(value)
    for prefix in ("AlbSg", "AppSg", "MigrationSg", "RotationSg", "DbSg", "CacheSg", "EndpointSg"):
        if lid.startswith(prefix):
            return prefix
    return lid


def _ingress_sources(template: dict, target: str) -> set[tuple[str, int]]:
    sources = set()
    for body in resources_of(template, "AWS::EC2::SecurityGroupIngress").values():
        props = body["Properties"]
        if _sg_prefix(props["GroupId"]) == target:
            assert "SourceSecurityGroupId" in props, f"{target} ingress must name a security group"
            sources.add((_sg_prefix(props["SourceSecurityGroupId"]), props["FromPort"]))
    return sources


def test_three_azs_and_three_tiers(templates):
    subnets = resources_of(templates["network"], "AWS::EC2::Subnet")
    assert len(subnets) == 9
    azs = {b["Properties"]["AvailabilityZone"] for b in subnets.values()}
    assert azs == {"ap-south-1a", "ap-south-1b", "ap-south-1c"}
    assert len(resources_of(templates["network"], "AWS::EC2::VPC")) == 1


def test_no_nat_gateway_and_only_public_subnets_reach_the_internet(templates):
    net = templates["network"]
    assert not resources_of(net, "AWS::EC2::NatGateway")
    routes = resources_of(net, "AWS::EC2::Route")
    assert len(routes) == 3, "Only the three public route tables may have a route"
    for logical, body in routes.items():
        assert "GatewayId" in body["Properties"], logical
        assert "publicSubnet" in logical_id(body["Properties"]["RouteTableId"]), (
            f"{logical} gives an app or data subnet an internet route"
        )


def test_public_subnets_do_not_auto_assign_public_ips(templates):
    for logical, body in resources_of(templates["network"], "AWS::EC2::Subnet").items():
        if "publicSubnet" in logical:
            assert body["Properties"]["MapPublicIpOnLaunch"] is False


def test_private_endpoints_exist(templates):
    endpoints = resources_of(templates["network"], "AWS::EC2::VPCEndpoint")
    kinds = {}
    for body in endpoints.values():
        kinds[body["Properties"]["VpcEndpointType"]] = kinds.get(body["Properties"]["VpcEndpointType"], 0) + 1
        if body["Properties"]["VpcEndpointType"] == "Interface":
            assert body["Properties"]["PrivateDnsEnabled"] is True
    assert kinds == {"Gateway": 1, "Interface": 4}  # S3; ECR api, ECR dkr, Logs, Secrets Manager.


def test_data_tier_accepts_connections_only_from_the_application_side_groups(templates):
    """SC-008. No CIDR source anywhere, and the exact set of allowed sources."""
    net = templates["network"]
    assert _ingress_sources(net, "DbSg") == {("AppSg", 5432), ("MigrationSg", 5432), ("RotationSg", 5432)}
    assert _ingress_sources(net, "CacheSg") == {("AppSg", 6379)}
    assert _ingress_sources(net, "EndpointSg") == {("AppSg", 443), ("MigrationSg", 443), ("RotationSg", 443)}
    assert _ingress_sources(net, "AppSg") == {("AlbSg", 8080)}


def test_no_security_group_rule_uses_a_cidr_source(templates):
    net = templates["network"]
    for logical, body in resources_of(net, "AWS::EC2::SecurityGroupIngress").items():
        assert "CidrIp" not in body["Properties"] and "CidrIpv6" not in body["Properties"], logical
    for logical, body in resources_of(net, "AWS::EC2::SecurityGroupEgress").items():
        props = body["Properties"]
        assert props.get("CidrIp") != "0.0.0.0/0" and "CidrIpv6" not in props, logical


def test_security_groups_have_no_inline_rules_and_no_open_egress(templates):
    for logical, body in resources_of(templates["network"], "AWS::EC2::SecurityGroup").items():
        props = body["Properties"]
        assert "SecurityGroupIngress" not in props, logical
        for rule in props.get("SecurityGroupEgress", []):
            # CDK emits one "disallow all traffic" placeholder when outbound is closed.
            assert rule["CidrIp"] == "255.255.255.255/32", f"{logical} has open egress"


def test_vpc_flow_logs_go_to_an_encrypted_retained_log_group(templates):
    net = templates["network"]
    assert len(resources_of(net, "AWS::EC2::FlowLog")) == 1
    groups = resources_of(net, "AWS::Logs::LogGroup")
    assert len(groups) == 1
    group = next(iter(groups.values()))
    assert group["Properties"]["RetentionInDays"] == 365
    assert "KmsKeyId" in group["Properties"]
    assert group["DeletionPolicy"] == "Retain"


def test_default_security_group_is_locked_down(templates):
    custom = resources_of(templates["network"], "Custom::VpcRestrictDefaultSG")
    assert len(custom) == 1
