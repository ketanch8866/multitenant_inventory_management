-- =====================================================================
-- Ending every session of one user (password change, deletion, "log out everywhere") and of a whole
-- tenant (suspension) must not scan the table. Only live tokens ever need revoking, hence the partial indexes.
-- =====================================================================
CREATE INDEX idx_refresh_tokens_principal ON refresh_tokens (principal_type, principal_id) WHERE revoked_at IS NULL;

CREATE INDEX idx_refresh_tokens_tenant ON refresh_tokens (tenant_id) WHERE revoked_at IS NULL AND tenant_id IS NOT NULL;
