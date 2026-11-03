-- Run against the application database before deployment when Hibernate schema updates are disabled.
BEGIN;
ALTER TABLE users ADD COLUMN IF NOT EXISTS disabled boolean NOT NULL DEFAULT false;
ALTER TABLE users ADD COLUMN IF NOT EXISTS token_version bigint NOT NULL DEFAULT 0;
-- Fails on duplicate personal IDs so they can be reconciled before deployment.
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_personal_id_unique ON users(personal_id);
CREATE TABLE IF NOT EXISTS admin_audit_event (
    id varchar(255) PRIMARY KEY,
    created_at timestamptz,
    actor varchar(255),
    action varchar(255),
    target varchar(255)
);
CREATE TABLE IF NOT EXISTS system_backup (
    id varchar(255) PRIMARY KEY,
    type varchar(255),
    status varchar(255),
    name varchar(255),
    size_bytes bigint NOT NULL DEFAULT 0,
    sha256 varchar(255),
    created_by varchar(255),
    created_at timestamptz,
    description varchar(500),
    error varchar(255)
);
COMMIT;
