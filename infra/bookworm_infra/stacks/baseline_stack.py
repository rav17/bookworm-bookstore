"""Per-account security, audit and cost baseline (US2: FR-004, FR-005, FR-006).

Organization-level controls (organization trail, service control policies,
delegated administrators) need the management account and are NOT created here.
See specs/013-aws-infrastructure/research.md.
"""

from __future__ import annotations

from aws_cdk import Duration, RemovalPolicy, Stack, aws_budgets as budgets
from aws_cdk import aws_cloudtrail as cloudtrail
from aws_cdk import aws_config as config
from aws_cdk import aws_guardduty as guardduty
from aws_cdk import aws_iam as iam
from aws_cdk import aws_kms as kms
from aws_cdk import aws_s3 as s3
from aws_cdk import aws_securityhub as securityhub
from constructs import Construct

from ..config import EnvironmentConfig
from ..nag import acknowledge


class BaselineStack(Stack):
    def __init__(self, scope: Construct, construct_id: str, *, cfg: EnvironmentConfig, **kwargs) -> None:
        super().__init__(scope, construct_id, **kwargs)
        self.cfg = cfg
        self.termination_protection = True

        # One customer-managed key per data class, rotation on (FR-006).
        self.database_key = self._key("Database", "database", "RDS storage, snapshots and Performance Insights")
        self.secrets_key = self._key("Secrets", "secrets", "Secrets Manager secrets")
        self.logs_key = self._key("Logs", "logs", "Audit logs and CloudWatch Logs")
        self.storage_key = self._key("Storage", "storage", "S3 buckets for application assets")
        self.images_key = self._key("Images", "images", "ECR container images")

        self._allow_cloudwatch_logs_to_use_logs_key()
        self.logs_bucket = self._logs_bucket()
        self._audit_trail()
        if cfg.enable_config:
            self._config_recorder()
        if cfg.enable_guardduty:
            self._guardduty()
        if cfg.enable_security_hub:
            self._security_hub()
        self._budget()

    # ---- keys -------------------------------------------------------------------------
    def _key(self, construct_id: str, purpose: str, description: str) -> kms.Key:
        return kms.Key(
            self,
            f"{construct_id}Key",
            alias=f"alias/{self.cfg.prefix}-{purpose}",
            description=f"{self.cfg.prefix}: {description}",
            enable_key_rotation=True,
            removal_policy=RemovalPolicy.RETAIN,
        )

    def _allow_cloudwatch_logs_to_use_logs_key(self) -> None:
        # Needed so log groups (for example VPC flow logs) can be encrypted with this key.
        self.logs_key.add_to_resource_policy(
            iam.PolicyStatement(
                sid="AllowCloudWatchLogs",
                principals=[iam.ServicePrincipal(f"logs.{self.region}.amazonaws.com")],
                actions=[
                    "kms:Encrypt*",
                    "kms:Decrypt*",
                    "kms:ReEncrypt*",
                    "kms:GenerateDataKey*",
                    "kms:Describe*",
                ],
                resources=["*"],
                conditions={
                    "ArnLike": {
                        "kms:EncryptionContext:aws:logs:arn": f"arn:{self.partition}:logs:{self.region}:{self.account}:*"
                    }
                },
            )
        )

    # ---- log storage ------------------------------------------------------------------
    def _logs_bucket(self) -> s3.Bucket:
        bucket = s3.Bucket(
            self,
            "LogsBucket",
            encryption=s3.BucketEncryption.KMS,
            encryption_key=self.logs_key,
            bucket_key_enabled=True,
            block_public_access=s3.BlockPublicAccess.BLOCK_ALL,
            enforce_ssl=True,
            versioned=True,
            object_ownership=s3.ObjectOwnership.BUCKET_OWNER_ENFORCED,
            removal_policy=RemovalPolicy.RETAIN,
            lifecycle_rules=[
                s3.LifecycleRule(
                    id="age-out-logs",
                    transitions=[
                        s3.Transition(
                            storage_class=s3.StorageClass.INFREQUENT_ACCESS,
                            transition_after=Duration.days(90),
                        )
                    ],
                    expiration=Duration.days(self.cfg.log_retention_days),
                    noncurrent_version_expiration=Duration.days(30),
                    abort_incomplete_multipart_upload_after=Duration.days(7),
                )
            ],
        )
        acknowledge(
            bucket,
            "AwsSolutions-S1",
            "This bucket is the audit log destination. Server access logging to a second bucket "
            "would only move the same question to that bucket. Object access is covered by CloudTrail.",
        )
        return bucket

    # ---- audit and detection ----------------------------------------------------------
    def _audit_trail(self) -> None:
        cloudtrail.Trail(
            self,
            "AuditTrail",
            bucket=self.logs_bucket,
            s3_key_prefix="cloudtrail",
            encryption_key=self.logs_key,
            is_multi_region_trail=True,  # Required to capture global-service events such as IAM.
            include_global_service_events=True,
            enable_file_validation=True,
        )

    def _config_recorder(self) -> None:
        role = iam.Role(
            self,
            "ConfigRole",
            assumed_by=iam.ServicePrincipal("config.amazonaws.com"),
            managed_policies=[iam.ManagedPolicy.from_aws_managed_policy_name("service-role/AWS_ConfigRole")],
        )
        acknowledge(
            role,
            "AwsSolutions-IAM4",
            "AWS_ConfigRole is the AWS managed policy that AWS documents for the Config service role.",
        )
        self.logs_key.grant(role, "kms:Encrypt", "kms:Decrypt", "kms:GenerateDataKey")
        self.logs_bucket.add_to_resource_policy(
            iam.PolicyStatement(
                sid="AwsConfigBucketPermissionsCheck",
                principals=[iam.ServicePrincipal("config.amazonaws.com")],
                actions=["s3:GetBucketAcl", "s3:ListBucket"],
                resources=[self.logs_bucket.bucket_arn],
                conditions={"StringEquals": {"AWS:SourceAccount": self.account}},
            )
        )
        self.logs_bucket.add_to_resource_policy(
            iam.PolicyStatement(
                sid="AwsConfigBucketDelivery",
                principals=[iam.ServicePrincipal("config.amazonaws.com")],
                actions=["s3:PutObject"],
                resources=[self.logs_bucket.arn_for_objects(f"config/AWSLogs/{self.account}/Config/*")],
                conditions={
                    "StringEquals": {
                        "s3:x-amz-acl": "bucket-owner-full-control",
                        "AWS:SourceAccount": self.account,
                    }
                },
            )
        )
        recorder = config.CfnConfigurationRecorder(
            self,
            "ConfigRecorder",
            role_arn=role.role_arn,
            recording_group=config.CfnConfigurationRecorder.RecordingGroupProperty(
                all_supported=True, include_global_resource_types=True
            ),
        )
        channel = config.CfnDeliveryChannel(
            self,
            "ConfigDeliveryChannel",
            s3_bucket_name=self.logs_bucket.bucket_name,
            s3_key_prefix="config",
            s3_kms_key_arn=self.logs_key.key_arn,
        )
        channel.add_resource_dependency(recorder)
        self.config_recorder = recorder

    def _guardduty(self) -> None:
        guardduty.CfnDetector(
            self,
            "GuardDuty",
            enable=True,
            finding_publishing_frequency="FIFTEEN_MINUTES",
            features=[
                guardduty.CfnDetector.CFNFeatureConfigurationProperty(name=name, status="ENABLED")
                for name in ("S3_DATA_EVENTS", "RDS_LOGIN_EVENTS", "EBS_MALWARE_PROTECTION")
            ],
        )

    def _security_hub(self) -> None:
        hub = securityhub.CfnHub(
            self,
            "SecurityHub",
            enable_default_standards=True,
            control_finding_generator="SECURITY_CONTROL",
        )
        if self.cfg.enable_config:
            hub.add_resource_dependency(self.config_recorder)

    # ---- cost -------------------------------------------------------------------------
    def _budget(self) -> None:
        subscriber = budgets.CfnBudget.SubscriberProperty(
            subscription_type="EMAIL", address=self.cfg.budget_email
        )

        def notification(kind: str, percent: int) -> budgets.CfnBudget.NotificationWithSubscribersProperty:
            return budgets.CfnBudget.NotificationWithSubscribersProperty(
                notification=budgets.CfnBudget.NotificationProperty(
                    notification_type=kind,
                    comparison_operator="GREATER_THAN",
                    threshold=percent,
                    threshold_type="PERCENTAGE",
                ),
                subscribers=[subscriber],
            )

        budgets.CfnBudget(
            self,
            "MonthlyBudget",
            budget=budgets.CfnBudget.BudgetDataProperty(
                budget_name=f"{self.cfg.prefix}-monthly",
                budget_type="COST",
                time_unit="MONTHLY",
                budget_limit=budgets.CfnBudget.SpendProperty(amount=self.cfg.budget_usd, unit="USD"),
            ),
            notifications_with_subscribers=[
                notification("ACTUAL", 50),
                notification("ACTUAL", 80),
                notification("ACTUAL", 100),
                notification("FORECASTED", 100),
            ],
        )
