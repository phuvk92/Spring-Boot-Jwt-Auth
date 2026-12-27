-- V41: Add account_support boolean flag to users table
-- Backward-compatible migration. Existing accounts default to FALSE; ADMIN accounts cannot have account_support = TRUE.
-- Rollback plan:
--   ALTER TABLE users DROP CONSTRAINT IF EXISTS chk_users_admin_not_account_support;
--   DROP INDEX IF EXISTS idx_users_account_support;
--   ALTER TABLE users DROP COLUMN IF EXISTS account_support;

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS account_support BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE users
SET account_support = FALSE
WHERE role = 'ADMIN' AND account_support IS TRUE;

ALTER TABLE users
    DROP CONSTRAINT IF EXISTS chk_users_admin_not_account_support;

ALTER TABLE users
    ADD CONSTRAINT chk_users_admin_not_account_support
        CHECK (role <> 'ADMIN' OR account_support = FALSE);

CREATE INDEX IF NOT EXISTS idx_users_account_support ON users (account_support);
