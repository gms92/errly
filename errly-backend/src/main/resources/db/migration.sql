-- Migration: OAuth2 login support
-- Run this before deploying the version with OAuth2 login

-- 1. Allow users to have no password (OAuth-only accounts)
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;

-- 2. Create table to track OAuth provider connections
CREATE TABLE oauth_accounts (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    provider VARCHAR(50) NOT NULL,
    provider_id VARCHAR(255) NOT NULL,
    CONSTRAINT uq_oauth_provider UNIQUE (provider, provider_id)
);

ALTER TABLE projects
    ADD COLUMN tracked_method_alert_emails_enabled BOOLEAN NOT NULL DEFAULT FALSE;
