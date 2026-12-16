-- One-time database role bootstrap (spec FR-010). CDK cannot run SQL, so a person runs this once
-- per environment after the data stack is deployed. See infra/README.md, "Database role bootstrap".
--
-- Run as the admin user (secret bookworm-<env>/db/admin), never from the application:
--   psql "host=<endpoint> dbname=bookworm user=bookworm_admin sslmode=verify-full" \
--        -v runtime_password="$RUNTIME_PW" -v migration_password="$MIGRATION_PW" -f bootstrap_roles.sql
-- Read the two passwords from Secrets Manager into shell variables without echoing them.
--
-- Design:
--   bookworm_owner    group role that OWNS every object. Flyway must run "SET ROLE bookworm_owner"
--                     (spring.flyway.init-sqls) so ownership does not depend on which alternating user
--                     ran the migration. That Flyway setting belongs to the later migration-task increment.
--   bookworm_app_dml  group role with data access only. It cannot create or alter anything.
--   bookworm_runtime / bookworm_migration  login users whose passwords Secrets Manager rotates. The
--                     rotation function clones a user and its group memberships, so privileges live on
--                     the group roles and carry over. VERIFY this in staging (task T022).

\set ON_ERROR_STOP on

CREATE ROLE bookworm_owner NOLOGIN;
CREATE ROLE bookworm_app_dml NOLOGIN;
CREATE ROLE bookworm_runtime LOGIN PASSWORD :'runtime_password' IN ROLE bookworm_app_dml;
CREATE ROLE bookworm_migration LOGIN PASSWORD :'migration_password' IN ROLE bookworm_owner;

GRANT CONNECT ON DATABASE bookworm TO bookworm_owner, bookworm_app_dml;

REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO bookworm_owner;
GRANT USAGE ON SCHEMA public TO bookworm_app_dml;

-- Tables and sequences the owner creates later become readable and writable by the runtime group.
ALTER DEFAULT PRIVILEGES FOR ROLE bookworm_owner IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO bookworm_app_dml;
ALTER DEFAULT PRIVILEGES FOR ROLE bookworm_owner IN SCHEMA public
    GRANT USAGE, SELECT ON SEQUENCES TO bookworm_app_dml;

-- Check, expected: runtime has no CREATE on the schema, migration (via owner) has it.
SELECT has_schema_privilege('bookworm_runtime', 'public', 'CREATE')   AS runtime_can_create,
       has_schema_privilege('bookworm_migration', 'public', 'CREATE') AS migration_can_create;
