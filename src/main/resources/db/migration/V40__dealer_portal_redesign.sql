-- V40__dealer_portal_redesign.sql
-- Additive, backward-compatible extensions for Dealer Portal redesign:
-- 1. Additional dealer_branding fields (receipt footer, receipt/PDF toggles, custom image storage keys).
-- 2. users.default_unit for user profile measurement preference (mm, cm, inch).

ALTER TABLE dealer_branding
    ADD COLUMN IF NOT EXISTS receipt_footer VARCHAR(500),
    ADD COLUMN IF NOT EXISTS print_logo_on_receipt BOOLEAN,
    ADD COLUMN IF NOT EXISTS watermark_pdf BOOLEAN,
    ADD COLUMN IF NOT EXISTS login_bg_storage_key VARCHAR(500),
    ADD COLUMN IF NOT EXISTS login_bg_filename VARCHAR(255),
    ADD COLUMN IF NOT EXISTS login_bg_content_type VARCHAR(100),
    ADD COLUMN IF NOT EXISTS watermark_storage_key VARCHAR(500),
    ADD COLUMN IF NOT EXISTS watermark_filename VARCHAR(255),
    ADD COLUMN IF NOT EXISTS watermark_content_type VARCHAR(100),
    ADD COLUMN IF NOT EXISTS app_icon_storage_key VARCHAR(500),
    ADD COLUMN IF NOT EXISTS app_icon_filename VARCHAR(255),
    ADD COLUMN IF NOT EXISTS app_icon_content_type VARCHAR(100);

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS default_unit VARCHAR(20);
