-- =====================================================================
-- TENANT_SCHEMA_STATE — which version of the tenant schema each tenant database is at, as recorded by the
-- tenant schema migrator (TenantSchemaMigrator). The request path reads it to refuse tenants whose database is
-- behind what the running code needs; the migrator reads it to find the tenants that still need work.
--
-- No row means "nobody has recorded a version yet", which the gate treats as behind (fail closed).
-- A failed attempt keeps the last known version and only bumps attempts / last_error, so the backoff can grow.
-- =====================================================================
CREATE TABLE tenant_schema_state
(
    tenant_id       VARCHAR(36)  NOT NULL,
    schema_version  VARCHAR(50),
    status          VARCHAR(20)  NOT NULL,
    attempts        INTEGER      NOT NULL DEFAULT 0,
    last_error      TEXT,
    last_attempt_at TIMESTAMPTZ,
    updated_at      TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_tenant_schema_state PRIMARY KEY (tenant_id),
    CONSTRAINT fk_tenant_schema_state_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE CASCADE,
    CONSTRAINT ck_tenant_schema_state_status CHECK (status IN ('MIGRATED', 'FAILED')),
    CONSTRAINT ck_tenant_schema_state_attempts CHECK (attempts >= 0)
);

COMMENT ON TABLE tenant_schema_state IS 'Schema version of each tenant database, written by the tenant schema migrator and read by the request-path gate.';
COMMENT ON COLUMN tenant_schema_state.schema_version IS 'Flyway-style version (for example 2 or 1.4) of the last successful migration. Null until one succeeded.';
