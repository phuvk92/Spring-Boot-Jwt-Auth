-- V38__login_session_heartbeat_tracking.sql
-- Additive migration for realtime session monitoring, login/logout tracking, and heartbeat presence.
-- Safe and non-destructive: does NOT drop or mutate historical records.

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS last_logout_at TIMESTAMP WITHOUT TIME ZONE,
    ADD COLUMN IF NOT EXISTS last_seen_at TIMESTAMP WITHOUT TIME ZONE;

ALTER TABLE user_devices
    ADD COLUMN IF NOT EXISTS last_keycloak_session_id VARCHAR(64),
    ADD COLUMN IF NOT EXISTS last_logout_at TIMESTAMP WITHOUT TIME ZONE,
    ADD COLUMN IF NOT EXISTS last_session_status VARCHAR(32),
    ADD COLUMN IF NOT EXISTS client_type VARCHAR(32),
    ADD COLUMN IF NOT EXISTS client_version VARCHAR(64);

CREATE TABLE IF NOT EXISTS user_session_events (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    username VARCHAR(255) NOT NULL,
    role VARCHAR(20),
    dealer_id BIGINT,
    dealer_name VARCHAR(255),
    client_type VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    client_version VARCHAR(64),
    device_id VARCHAR(128),
    device_reg_id BIGINT,
    device_name VARCHAR(255),
    session_id VARCHAR(64),
    event_type VARCHAR(40) NOT NULL,
    result VARCHAR(20) NOT NULL,
    error_code VARCHAR(64),
    ip_address VARCHAR(64),
    details TEXT,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_user_session_events_created_at
    ON user_session_events(created_at DESC);

CREATE INDEX IF NOT EXISTS idx_user_session_events_user_created
    ON user_session_events(user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_user_session_events_dealer_created
    ON user_session_events(dealer_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_user_session_events_event_type_created
    ON user_session_events(event_type, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_user_session_events_client_type_created
    ON user_session_events(client_type, created_at DESC);
