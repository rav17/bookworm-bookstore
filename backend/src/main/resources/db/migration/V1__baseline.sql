-- Baseline migration: it contains no business tables.
-- It only removes the default CREATE privilege on the public schema from PUBLIC,
-- so that application roles cannot create objects there unless explicitly granted.
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
