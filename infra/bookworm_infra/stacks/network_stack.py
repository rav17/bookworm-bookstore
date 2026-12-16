"""Three-AZ VPC with public, application and data tiers (US3: FR-007).

- No NAT gateway. The application makes no outbound internet calls today.
- Application and data subnets are isolated (no route to the internet).
- Private endpoints serve ECR, CloudWatch Logs, Secrets Manager and S3.
- Security groups reference each other, never CIDR ranges, and deny egress by default.
"""

from __future__ import annotations

from aws_cdk import RemovalPolicy, Stack, aws_ec2 as ec2
from aws_cdk import aws_kms as kms
from aws_cdk import aws_logs as logs
from constructs import Construct

from ..config import EnvironmentConfig
from ..nag import acknowledge

APP_PORT = 8080
POSTGRES_PORT = 5432
VALKEY_PORT = 6379


class NetworkStack(Stack):
    def __init__(
        self,
        scope: Construct,
        construct_id: str,
        *,
        cfg: EnvironmentConfig,
        logs_key: kms.IKey,
        **kwargs,
    ) -> None:
        super().__init__(scope, construct_id, **kwargs)
        self.cfg = cfg

        self.vpc = ec2.Vpc(
            self,
            "Vpc",
            ip_addresses=ec2.IpAddresses.cidr(cfg.vpc_cidr),
            availability_zones=list(cfg.azs),
            nat_gateways=0,
            restrict_default_security_group=True,
            subnet_configuration=[
                # Only what a CloudFront VPC origin needs (internet gateway). No workloads run here.
                ec2.SubnetConfiguration(
                    name="public",
                    subnet_type=ec2.SubnetType.PUBLIC,
                    cidr_mask=24,
                    map_public_ip_on_launch=False,
                ),
                ec2.SubnetConfiguration(name="app", subnet_type=ec2.SubnetType.PRIVATE_ISOLATED, cidr_mask=22),
                ec2.SubnetConfiguration(name="data", subnet_type=ec2.SubnetType.PRIVATE_ISOLATED, cidr_mask=24),
            ],
        )
        self.app_subnets = ec2.SubnetSelection(subnet_group_name="app")
        self.data_subnets = ec2.SubnetSelection(subnet_group_name="data")

        self._flow_logs(logs_key)
        self._security_groups()
        self._endpoints()
        acknowledge(
            self.endpoint_sg,
            "AwsSolutions-EC23",
            "The rule cannot evaluate security-group peers and reports an error instead of a finding. "
            "Every ingress rule on this group names another security group as its source, never a CIDR "
            "range. test_network.py asserts that no data or endpoint rule allows a CIDR source.",
        )

    # ---- flow logs --------------------------------------------------------------------
    def _flow_logs(self, logs_key: kms.IKey) -> None:
        group = logs.LogGroup(
            self,
            "FlowLogGroup",
            retention=logs.RetentionDays.ONE_YEAR,
            encryption_key=logs_key,
            removal_policy=RemovalPolicy.RETAIN,
        )
        flow_log = ec2.FlowLog(
            self,
            "FlowLog",
            resource_type=ec2.FlowLogResourceType.from_vpc(self.vpc),
            destination=ec2.FlowLogDestination.to_cloud_watch_logs(group),
            traffic_type=ec2.FlowLogTrafficType.ALL,
        )
        acknowledge(
            flow_log,
            "AwsSolutions-IAM5",
            "The CDK-generated flow log role may write to any stream in the one log group "
            "it is bound to. The wildcard is the stream name only.",
        )

    # ---- security groups --------------------------------------------------------------
    def _sg(self, construct_id: str, description: str) -> ec2.SecurityGroup:
        return ec2.SecurityGroup(
            self,
            construct_id,
            vpc=self.vpc,
            description=description,
            allow_all_outbound=False,
            # Standalone rules avoid dependency cycles between groups that reference each other.
            disable_inline_rules=True,
        )

    def _security_groups(self) -> None:
        self.alb_sg = self._sg("AlbSg", "Internal load balancer (rules added by the compute increment)")
        self.app_sg = self._sg("AppSg", "Application tasks")
        self.migration_sg = self._sg("MigrationSg", "One-off database migration task")
        self.rotation_sg = self._sg("RotationSg", "Secret rotation function")
        self.db_sg = self._sg("DbSg", "PostgreSQL database")
        self.cache_sg = self._sg("CacheSg", "Session store")
        self.endpoint_sg = self._sg("EndpointSg", "Interface VPC endpoints")

        # Request path: load balancer -> tasks.
        self.app_sg.add_ingress_rule(self.alb_sg, ec2.Port.tcp(APP_PORT), "From the load balancer")
        self.alb_sg.add_egress_rule(self.app_sg, ec2.Port.tcp(APP_PORT), "To application tasks")

        # Data path: only the application tier, the migration task and the rotation function reach the database.
        for source, label in (
            (self.app_sg, "application tasks"),
            (self.migration_sg, "migration task"),
            (self.rotation_sg, "secret rotation"),
        ):
            self.db_sg.add_ingress_rule(source, ec2.Port.tcp(POSTGRES_PORT), f"From {label}")
            source.add_egress_rule(self.db_sg, ec2.Port.tcp(POSTGRES_PORT), "To the database")

        # Session store: application tasks only.
        self.cache_sg.add_ingress_rule(self.app_sg, ec2.Port.tcp(VALKEY_PORT), "From application tasks")
        self.app_sg.add_egress_rule(self.cache_sg, ec2.Port.tcp(VALKEY_PORT), "To the session store")

        # AWS APIs through interface endpoints and the S3 gateway endpoint.
        s3_prefix_list = ec2.Peer.prefix_list(self.cfg.s3_prefix_list_id)
        for source, label in (
            (self.app_sg, "application tasks"),
            (self.migration_sg, "migration task"),
            (self.rotation_sg, "secret rotation"),
        ):
            self.endpoint_sg.add_ingress_rule(source, ec2.Port.tcp(443), f"From {label}")
            source.add_egress_rule(self.endpoint_sg, ec2.Port.tcp(443), "To interface endpoints")
        for source in (self.app_sg, self.migration_sg):
            source.add_egress_rule(s3_prefix_list, ec2.Port.tcp(443), "To S3 through the gateway endpoint (image layers)")

    # ---- endpoints --------------------------------------------------------------------
    def _endpoints(self) -> None:
        self.vpc.add_gateway_endpoint(
            "S3Endpoint",
            service=ec2.GatewayVpcEndpointAwsService.S3,
            subnets=[self.app_subnets],
        )
        for name, service in (
            ("EcrApi", ec2.InterfaceVpcEndpointAwsService.ECR),
            ("EcrDocker", ec2.InterfaceVpcEndpointAwsService.ECR_DOCKER),
            ("Logs", ec2.InterfaceVpcEndpointAwsService.CLOUDWATCH_LOGS),
            ("SecretsManager", ec2.InterfaceVpcEndpointAwsService.SECRETS_MANAGER),
        ):
            self.vpc.add_interface_endpoint(
                f"{name}Endpoint",
                service=service,
                subnets=self.app_subnets,
                security_groups=[self.endpoint_sg],
                private_dns_enabled=True,
                # open=True would allow the whole VPC CIDR. Access is granted by security group only.
                open=False,
            )
