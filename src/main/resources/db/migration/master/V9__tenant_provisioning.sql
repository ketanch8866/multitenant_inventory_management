-- =====================================================================
-- P0-3: provisioning that remembers where it is and why it stopped.
--
-- A tenant being provisioned carries the step it will run next (or the one that failed), and a lease: the worker that
-- holds it and until when. A worker that dies lets its lease run out and another resumes at the recorded step, which
-- is safe because every step can be repeated. Every step that runs, whether it worked or not, leaves a row in
-- tenant_provisioning_steps.
-- =====================================================================
ALTER TABLE tenants
    ADD COLUMN provisioning_step        VARCHAR(30),
    ADD COLUMN provisioning_lease_owner VARCHAR(100),
    ADD COLUMN provisioning_lease_until TIMESTAMPTZ,
    ADD COLUMN activated_at             TIMESTAMPTZ,
    ADD CONSTRAINT ck_tenants_provisioning_step
        CHECK (provisioning_step IS NULL OR provisioning_step IN ('CREATE_DATABASE', 'MIGRATE_SCHEMA', 'SEED_ADMIN'));

COMMENT ON COLUMN tenants.provisioning_step IS 'The provisioning step to run next, or the step that failed. Null once the tenant is active.';
COMMENT ON COLUMN tenants.activated_at IS 'When provisioning finished. For tenants that existed before this column, the creation time stands in for it.';

-- A tenant that never finished provisioning under the old code starts again from the first step.
UPDATE tenants SET provisioning_step = 'CREATE_DATABASE'
 WHERE status IN ('PROVISIONING', 'FAILED') AND provisioning_step IS NULL;

UPDATE tenants SET activated_at = created_at
 WHERE status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE') AND activated_at IS NULL;

-- The admin password hash is only here until the admin user has been seeded into users; afterwards it is a second
-- copy of a secret that nothing reads.
ALTER TABLE tenants ALTER COLUMN admin_password DROP NOT NULL;

UPDATE tenants SET admin_password = NULL WHERE status NOT IN ('PROVISIONING', 'FAILED');

-- contract: two companies may both have an admin called "admin", and users already enforces the pair per tenant,
-- which is the right scope; the platform-wide uniqueness only ever blocked a legitimate sign-up.
DROP INDEX uk_tenants_admin_email;
DROP INDEX uk_tenants_admin_username;

-- The worker's claim looks for the oldest tenant that is waiting; nothing else is in this index.
CREATE INDEX idx_tenants_provisioning ON tenants (created_at, id) WHERE status = 'PROVISIONING' AND deleted = FALSE;

CREATE TABLE tenant_provisioning_steps
(
    id          VARCHAR(36)  NOT NULL,
    tenant_id   VARCHAR(36)  NOT NULL,
    step        VARCHAR(30)  NOT NULL,
    attempt     INTEGER      NOT NULL,
    outcome     VARCHAR(10)  NOT NULL,
    error       TEXT,
    started_at  TIMESTAMPTZ  NOT NULL,
    finished_at TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_tenant_provisioning_steps PRIMARY KEY (id),
    CONSTRAINT fk_tenant_provisioning_steps_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE RESTRICT,
    CONSTRAINT ck_tenant_provisioning_steps_step CHECK (step IN ('CREATE_DATABASE', 'MIGRATE_SCHEMA', 'SEED_ADMIN')),
    CONSTRAINT ck_tenant_provisioning_steps_outcome CHECK (outcome IN ('OK', 'FAILED')),
    CONSTRAINT ck_tenant_provisioning_steps_attempt CHECK (attempt >= 1)
);

COMMENT ON TABLE tenant_provisioning_steps IS 'Append-only history of every provisioning step that ran: which tenant, which attempt, how it ended.';

CREATE INDEX idx_tenant_provisioning_steps_tenant ON tenant_provisioning_steps (tenant_id, finished_at);
