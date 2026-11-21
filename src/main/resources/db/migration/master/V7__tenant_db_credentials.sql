-- =====================================================================
-- TENANT_DB_CREDENTIALS — the PostgreSQL role each tenant's data-plane connections use, and its password.
--
-- The password is never stored in the clear: it is AES-256-GCM ciphertext (nonce followed by ciphertext and tag), bound
-- to the tenant id so it cannot be moved to another row, and key_id says which key encrypted it so keys can be
-- replaced one at a time. A database dump alone does not reveal a tenant database password; the key lives outside it.
-- =====================================================================
CREATE TABLE tenant_db_credentials
(
    tenant_id       VARCHAR(36) NOT NULL,
    db_user         VARCHAR(63) NOT NULL,
    password_cipher BYTEA       NOT NULL,
    key_id          VARCHAR(32) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    rotated_at      TIMESTAMPTZ,

    CONSTRAINT pk_tenant_db_credentials PRIMARY KEY (tenant_id),
    CONSTRAINT fk_tenant_db_credentials_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE CASCADE
);

COMMENT ON TABLE tenant_db_credentials IS 'Per-tenant database role and its encrypted password. Written by the tenant access provisioner.';
COMMENT ON COLUMN tenant_db_credentials.password_cipher IS 'AES-256-GCM: 12-byte nonce, then ciphertext and tag. The tenant id is the associated data.';
