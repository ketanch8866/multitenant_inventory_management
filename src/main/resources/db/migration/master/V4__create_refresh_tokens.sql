-- =====================================================================
-- REFRESH_TOKENS (control plane) - opaque, single-use refresh tokens.
--
-- Only the SHA-256 of a token is stored. A token is exchanged for its
-- successor exactly once (rotated_at). Every token issued by one login
-- shares a family_id, so replaying an already-exchanged token can revoke
-- the whole family (revoked_at). Successors keep the family's expires_at,
-- which makes it an absolute session limit.
--
-- No foreign keys on purpose: principal_id points at users or
-- platform_users depending on principal_type, and tenants are
-- soft-deleted, never removed.
--
-- Numbered V4, not V2: this database has already applied V3, and Flyway runs
-- with out-of-order disabled, so a lower version would fail validation.
-- =====================================================================
CREATE TABLE refresh_tokens
(
    id             UUID         NOT NULL,
    family_id      UUID         NOT NULL,
    token_hash     VARCHAR(64)  NOT NULL,
    principal_type VARCHAR(20)  NOT NULL,
    principal_id   VARCHAR(36)  NOT NULL,
    tenant_id      VARCHAR(36),
    issued_at      TIMESTAMPTZ  NOT NULL,
    expires_at     TIMESTAMPTZ  NOT NULL,
    rotated_at     TIMESTAMPTZ,
    revoked_at     TIMESTAMPTZ,
    ip             VARCHAR(45)  NOT NULL,
    user_agent     VARCHAR(512) NOT NULL,

    CONSTRAINT pk_refresh_tokens PRIMARY KEY (id),
    CONSTRAINT ck_refresh_tokens_hash CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_refresh_tokens_principal_type CHECK (principal_type IN ('TENANT_USER', 'PLATFORM_USER')),
    CONSTRAINT ck_refresh_tokens_tenant CHECK ((principal_type = 'TENANT_USER') = (tenant_id IS NOT NULL)),
    CONSTRAINT ck_refresh_tokens_lifetime CHECK (expires_at > issued_at)
);

-- Every refresh looks the token up by its hash; uniqueness doubles as a guard against hash collisions.
CREATE UNIQUE INDEX uk_refresh_tokens_token_hash ON refresh_tokens (token_hash);

-- Reuse detection revokes all tokens of one family.
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
