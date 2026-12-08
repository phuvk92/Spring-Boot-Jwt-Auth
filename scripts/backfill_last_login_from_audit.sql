-- Historical last_login_at reconciliation script (PostgreSQL: svg_manager)
-- STRICT RULES:
-- 1. Only backfill users.last_login_at when verifiable LOGIN_SUCCESS evidence exists in audit_logs.
-- 2. NEVER fabricate last_login_at from user_devices.last_seen_at.
-- 3. Leave accounts without verifiable LOGIN_SUCCESS evidence as NULL.
-- 4. Supports DRY RUN by default; pass -v apply=1 only after reviewing DRY RUN output and receiving approval.
--
-- Usage:
--   Dry Run: psql -U postgres -d svg_manager -f scripts/backfill_last_login_from_audit.sql
--   Apply:   psql -U postgres -d svg_manager -v apply=1 -f scripts/backfill_last_login_from_audit.sql

\if :{?apply}
\else
\set apply 0
\endif

BEGIN;

-- 1. DRY RUN REPORT: Inspect candidate users with last_login_at IS NULL and verifiable LOGIN_SUCCESS evidence
SELECT
    u.id AS user_id,
    u.username,
    u.role,
    u.last_login_at AS current_last_login_at,
    a.verified_last_login_at,
    a.login_success_count
FROM users u
LEFT JOIN (
    SELECT
        entity_id,
        actor,
        MAX(timestamp) AS verified_last_login_at,
        COUNT(*) AS login_success_count
    FROM audit_logs
    WHERE action = 'LOGIN_SUCCESS'
      AND entity = 'User'
    GROUP BY entity_id, actor
) a ON (a.entity_id = u.id OR a.actor = u.username)
WHERE u.deleted = false
  AND u.last_login_at IS NULL
ORDER BY u.id;

-- Summary counts
SELECT
    COUNT(*) FILTER (WHERE u.last_login_at IS NULL) AS total_null_last_login_users,
    COUNT(*) FILTER (WHERE u.last_login_at IS NULL AND a.verified_last_login_at IS NOT NULL) AS eligible_for_backfill,
    COUNT(*) FILTER (WHERE u.last_login_at IS NULL AND a.verified_last_login_at IS NULL) AS kept_null_no_evidence
FROM users u
LEFT JOIN (
    SELECT
        entity_id,
        MAX(timestamp) AS verified_last_login_at
    FROM audit_logs
    WHERE action = 'LOGIN_SUCCESS'
      AND entity = 'User'
      AND entity_id IS NOT NULL
    GROUP BY entity_id
) a ON a.entity_id = u.id
WHERE u.deleted = false;

\if :apply
-- 2. APPLY BACKFILL (only when explicitly invoked with -v apply=1)
WITH verified_logins AS (
    SELECT
        u.id AS user_id,
        MAX(a.timestamp) AS verified_last_login_at
    FROM users u
    JOIN audit_logs a
      ON a.action = 'LOGIN_SUCCESS'
     AND a.entity = 'User'
     AND (a.entity_id = u.id OR (a.entity_id IS NULL AND a.actor = u.username))
    WHERE u.deleted = false
      AND u.last_login_at IS NULL
    GROUP BY u.id
)
UPDATE users u
SET last_login_at = v.verified_last_login_at
FROM verified_logins v
WHERE u.id = v.user_id
  AND u.last_login_at IS NULL;

-- Verify post-backfill state
SELECT id, username, role, last_login_at
FROM users
WHERE deleted = false
ORDER BY id;

COMMIT;
\else
-- DRY RUN: roll back without modifying any rows
ROLLBACK;
\endif
