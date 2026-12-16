"""Managed data tier: PostgreSQL 18, session store and database secrets (US3: FR-008 to FR-010, FR-012).

Stateful resources live in their own stack so a change to the network or identity
stacks can never replace them. Everything here is retained or snapshotted on delete.
"""

from __future__ import annotations

from aws_cdk import CfnOutput, Duration, RemovalPolicy, Stack, aws_ec2 as ec2
from aws_cdk import aws_elasticache as elasticache
from aws_cdk import aws_kms as kms
from aws_cdk import aws_rds as rds
from aws_cdk import aws_secretsmanager as secretsmanager
from constructs import Construct

from ..config import EnvironmentConfig
from ..nag import acknowledge

DATABASE_NAME = "bookworm"
ADMIN_USERNAME = "bookworm_admin"
RUNTIME_USERNAME = "bookworm_runtime"
MIGRATION_USERNAME = "bookworm_migration"
# Characters that break JDBC URLs and shell quoting. Passwords are generated, never typed.
EXCLUDED_PASSWORD_CHARACTERS = " %+~`#$&*()|[]{}:;<>?!'/@\"\\="


class DataStack(Stack):
    def __init__(
        self,
        scope: Construct,
        construct_id: str,
        *,
        cfg: EnvironmentConfig,
        vpc: ec2.IVpc,
        data_subnets: ec2.SubnetSelection,
        db_sg: ec2.ISecurityGroup,
        cache_sg: ec2.ISecurityGroup,
        rotation_sg: ec2.ISecurityGroup,
        database_key: kms.IKey,
        secrets_key: kms.IKey,
        **kwargs,
    ) -> None:
        super().__init__(scope, construct_id, **kwargs)
        self.cfg = cfg
        self.termination_protection = True

        self.database = self._database(vpc, data_subnets, db_sg, database_key, secrets_key)
        self._rotate_admin_secret(vpc, data_subnets, rotation_sg)
        self.runtime_secret = self._app_secret(
            "Runtime", RUNTIME_USERNAME, vpc, data_subnets, rotation_sg, secrets_key
        )
        self.migration_secret = self._app_secret(
            "Migration", MIGRATION_USERNAME, vpc, data_subnets, rotation_sg, secrets_key
        )
        if cfg.enable_session_cache:
            self.session_cache = self._session_cache(vpc, data_subnets, cache_sg, database_key)

        # Names and ARNs only. Secret values are never written to outputs (FR-010).
        CfnOutput(self, "RuntimeSecretArn", value=self.runtime_secret.secret_arn)
        CfnOutput(self, "MigrationSecretArn", value=self.migration_secret.secret_arn)

    # ---- database ---------------------------------------------------------------------
    def _database(
        self,
        vpc: ec2.IVpc,
        subnets: ec2.SubnetSelection,
        sg: ec2.ISecurityGroup,
        database_key: kms.IKey,
        secrets_key: kms.IKey,
    ) -> rds.DatabaseInstance:
        engine = rds.DatabaseInstanceEngine.postgres(
            version=rds.PostgresEngineVersion.of(self.cfg.db_engine_version, self.cfg.db_engine_major)
        )
        parameter_group = rds.ParameterGroup(
            self,
            "DbParameters",
            engine=engine,
            description="Require TLS for every connection (FR-008)",
            parameters={"rds.force_ssl": "1"},
        )
        database = rds.DatabaseInstance(
            self,
            "Database",
            engine=engine,
            instance_type=ec2.InstanceType(self.cfg.db_instance_class),
            vpc=vpc,
            vpc_subnets=subnets,
            security_groups=[sg],
            publicly_accessible=False,
            multi_az=self.cfg.multi_az,
            database_name=DATABASE_NAME,
            credentials=rds.Credentials.from_generated_secret(
                ADMIN_USERNAME,
                secret_name=f"{self.cfg.prefix}/db/admin",
                encryption_key=secrets_key,
                exclude_characters=EXCLUDED_PASSWORD_CHARACTERS,
            ),
            parameter_group=parameter_group,
            storage_type=rds.StorageType.GP3,
            allocated_storage=50,
            max_allocated_storage=200,
            storage_encrypted=True,
            storage_encryption_key=database_key,
            backup_retention=Duration.days(self.cfg.backup_retention_days),
            preferred_backup_window="21:00-22:00",  # 02:30-03:30 IST
            preferred_maintenance_window="sun:22:00-sun:23:00",
            copy_tags_to_snapshot=True,
            delete_automated_backups=False,
            deletion_protection=True,
            removal_policy=RemovalPolicy.SNAPSHOT,
            auto_minor_version_upgrade=True,
            iam_authentication=True,
            enable_performance_insights=True,
            performance_insight_encryption_key=database_key,
            performance_insight_retention=rds.PerformanceInsightRetention.DEFAULT,
            monitoring_interval=Duration.seconds(60),
            cloudwatch_logs_exports=["postgresql", "upgrade"],
        )
        acknowledge(
            database,
            "AwsSolutions-IAM4[Policy::arn:<AWS::Partition>:iam::aws:policy/service-role/AmazonRDSEnhancedMonitoringRole]",
            "CDK creates the enhanced monitoring role with the AWS managed policy that AWS documents for it.",
        )
        acknowledge(
            database,
            "AwsSolutions-RDS11",
            "The default port is kept so standard tooling and the Spring datasource URL work unchanged. "
            "Access is restricted by security group to the application, migration and rotation groups.",
        )
        return database

    # ---- secrets ----------------------------------------------------------------------
    def _rotate_admin_secret(
        self, vpc: ec2.IVpc, subnets: ec2.SubnetSelection, rotation_sg: ec2.ISecurityGroup
    ) -> None:
        # Not database.add_rotation_single_user(): that adds a security group rule whose port
        # comes from this stack, which makes the network stack depend on the data stack.
        # The rotation security group already has an explicit rule to the database.
        self.database.secret.add_rotation_schedule(
            "AdminRotation",
            hosted_rotation=secretsmanager.HostedRotation.postgre_sql_single_user(
                vpc=vpc,
                vpc_subnets=subnets,
                security_groups=[rotation_sg],
                exclude_characters=EXCLUDED_PASSWORD_CHARACTERS,
            ),
            automatically_after=Duration.days(30),
        )

    def _app_secret(
        self,
        construct_id: str,
        username: str,
        vpc: ec2.IVpc,
        subnets: ec2.SubnetSelection,
        rotation_sg: ec2.ISecurityGroup,
        secrets_key: kms.IKey,
    ) -> secretsmanager.ISecret:
        secret = rds.DatabaseSecret(
            self,
            f"{construct_id}Secret",
            username=username,
            secret_name=f"{self.cfg.prefix}/db/{construct_id.lower()}",
            encryption_key=secrets_key,
            master_secret=self.database.secret,
            exclude_characters=EXCLUDED_PASSWORD_CHARACTERS,
        )
        attached = secret.attach(self.database)
        # Alternating-user rotation: the hosted multi-user function keeps a "_clone" user so a
        # running application never holds a password that was just invalidated.
        attached.add_rotation_schedule(
            f"{construct_id}Rotation",
            hosted_rotation=secretsmanager.HostedRotation.postgre_sql_multi_user(
                master_secret=self.database.secret,
                vpc=vpc,
                vpc_subnets=subnets,
                security_groups=[rotation_sg],
                exclude_characters=EXCLUDED_PASSWORD_CHARACTERS,
            ),
            automatically_after=Duration.days(30),
        )
        return attached

    # ---- session store ----------------------------------------------------------------
    def _session_cache(
        self,
        vpc: ec2.IVpc,
        subnets: ec2.SubnetSelection,
        cache_sg: ec2.ISecurityGroup,
        key: kms.IKey,
    ) -> elasticache.CfnServerlessCache:
        # Provisioned but unused until the application session change is specified and approved (FR-009).
        # Serverless caches always encrypt in transit, and this one also uses a customer-managed key at rest.
        return elasticache.CfnServerlessCache(
            self,
            "SessionCache",
            engine="valkey",
            major_engine_version="8",
            serverless_cache_name=f"{self.cfg.prefix}-sessions",
            description="Shared servlet session store (not yet used by the application)",
            kms_key_id=key.key_arn,
            security_group_ids=[cache_sg.security_group_id],
            subnet_ids=vpc.select_subnets(subnet_group_name=subnets.subnet_group_name).subnet_ids,
            cache_usage_limits=elasticache.CfnServerlessCache.CacheUsageLimitsProperty(
                data_storage=elasticache.CfnServerlessCache.DataStorageProperty(maximum=5, unit="GB"),
                ecpu_per_second=elasticache.CfnServerlessCache.ECPUPerSecondProperty(maximum=5000),
            ),
            snapshot_retention_limit=1,
            daily_snapshot_time="21:00",
        )
