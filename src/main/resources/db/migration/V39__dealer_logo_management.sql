-- V39__dealer_logo_management.sql
-- Additive migration for Dealer Logo CRUD, metadata tracking, and Logo Activity History.
-- Stores logo binary files on file storage (FileStorageService), keeping only metadata and server-generated storage keys in DB.

ALTER TABLE dealers
    ADD COLUMN IF NOT EXISTS logo_storage_key VARCHAR(500),
    ADD COLUMN IF NOT EXISTS logo_original_filename VARCHAR(255),
    ADD COLUMN IF NOT EXISTS logo_content_type VARCHAR(100),
    ADD COLUMN IF NOT EXISTS logo_file_size BIGINT,
    ADD COLUMN IF NOT EXISTS logo_width INTEGER,
    ADD COLUMN IF NOT EXISTS logo_height INTEGER,
    ADD COLUMN IF NOT EXISTS logo_sha256 VARCHAR(64),
    ADD COLUMN IF NOT EXISTS logo_version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS logo_updated_at TIMESTAMP WITHOUT TIME ZONE,
    ADD COLUMN IF NOT EXISTS logo_updated_by VARCHAR(255),
    ADD COLUMN IF NOT EXISTS logo_updated_by_user_id BIGINT;

CREATE TABLE IF NOT EXISTS dealer_logo_events (
    id BIGSERIAL PRIMARY KEY,
    dealer_id BIGINT NOT NULL REFERENCES dealers(id) ON DELETE CASCADE,
    dealer_code VARCHAR(50),
    dealer_name VARCHAR(255),
    actor_user_id BIGINT,
    actor_username VARCHAR(255),
    actor_role VARCHAR(32),
    action VARCHAR(40) NOT NULL,
    logo_version BIGINT NOT NULL DEFAULT 0,
    result VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
    original_filename VARCHAR(255),
    content_type VARCHAR(100),
    file_size BIGINT,
    details TEXT,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_dealer_logo_events_dealer_created
    ON dealer_logo_events (dealer_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_dealer_logo_events_created
    ON dealer_logo_events (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_dealer_logo_events_action_created
    ON dealer_logo_events (action, created_at DESC);
