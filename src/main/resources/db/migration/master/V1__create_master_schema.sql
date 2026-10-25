-- =====================================================================
-- MASTER DATABASE (Control Plane)
-- Runs on application startup via Spring Boot's auto-configured Flyway
-- (spring.flyway.locations=classpath:db/migration/common), against the
-- fixed `masterDataSource` bean — NEVER against a per-tenant database.
--
-- Contains: tenant registry + centralized identity (users/roles).
-- See MasterPersistenceConfig / TenantPersistenceConfig for the JPA
-- persistence-unit split that keeps these tables isolated from
-- TenantRoutingDataSource.
-- =====================================================================


-- SHARDS — registry of physical Postgres servers tenant databases can live on.
-- One row per Postgres server (not per database). A shard hosts many tenant DBs.
-- Column shape mirrors tenants/users (BaseEntity: id/created_at/created_by/
-- updated_at/updated_by/version/deleted) — id is app-generated (Hibernate
-- GenerationType.UUID), NOT a DB-side default, same as every other table here.
CREATE TABLE shards
(
    id                    VARCHAR(36)  NOT NULL,
    shard_key             VARCHAR(50)  NOT NULL,
    host                  VARCHAR(255) NOT NULL,
    port                  INT          NOT NULL DEFAULT 5432,
    status                VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    max_tenants           INT          NOT NULL DEFAULT 200,
    current_tenant_count  INT          NOT NULL DEFAULT 0,

    created_at            TIMESTAMPTZ  NOT NULL,
    created_by            VARCHAR(64)  NOT NULL,
    updated_at            TIMESTAMPTZ,
    updated_by            VARCHAR(64),
    version               BIGINT       NOT NULL DEFAULT 0,
    deleted               BOOLEAN      NOT NULL DEFAULT FALSE,

    CONSTRAINT pk_shards PRIMARY KEY (id),
    CONSTRAINT chk_shard_status CHECK (status IN ('ACTIVE', 'FULL', 'DRAINING')),
    CONSTRAINT chk_max_tenants_positive CHECK (max_tenants > 0),
    CONSTRAINT chk_tenant_count_nonneg CHECK (current_tenant_count >= 0)
);

CREATE UNIQUE INDEX uk_shards_shard_key ON shards (shard_key);
CREATE INDEX idx_shards_status_load ON shards (status, current_tenant_count);
-- =====================================================================
-- TENANTS — the tenant registry itself. One row per customer/company.
-- =====================================================================
CREATE TABLE tenants
(
    id                  VARCHAR(36)   NOT NULL,
    company_name        VARCHAR(255)  NOT NULL,
    company_code        VARCHAR(100)   NOT NULL,
    email               VARCHAR(255)  NOT NULL,
    slug                VARCHAR(55)   NOT NULL,   -- max 55: must fit inside DbName's "tenant_" + 55-char limit (PostgreSQL 63-char database-name ceiling)
    db_name             VARCHAR(63)   NOT NULL,   -- physical PostgreSQL database name for this tenant's isolated data
    status              VARCHAR(30)   NOT NULL,   -- PROVISIONING | ACTIVE | SUSPENDED | INACTIVE | FAILED
    provisioning_error  TEXT,
    shard_id            VARCHAR(36)   NOT NULL,
    admin_full_name     VARCHAR(255)  NOT NULL,
    admin_email         VARCHAR(255)  NOT NULL,
    admin_username      VARCHAR(255)  NOT NULL,
    admin_password      VARCHAR(255)  NOT NULL,   -- BCrypt hash only — application layer guarantees this, never raw

    created_at          TIMESTAMPTZ   NOT NULL,
    created_by          VARCHAR(64)   NOT NULL,
    updated_at          TIMESTAMPTZ,
    updated_by          VARCHAR(64),
    version     BIGINT       NOT NULL DEFAULT 0,
    provisioning_attempts INTEGER NOT NULL DEFAULT 0,
    last_provisioning_attempt_at TIMESTAMPTZ,
    deleted             BOOLEAN       NOT NULL DEFAULT FALSE,

    CONSTRAINT pk_tenants PRIMARY KEY (id),
    CONSTRAINT fk_tenants_shard FOREIGN KEY (shard_id) REFERENCES shards(id),
    CONSTRAINT ck_tenants_status CHECK (status IN ('PROVISIONING', 'ACTIVE', 'SUSPENDED', 'INACTIVE', 'FAILED'))
);

COMMENT ON TABLE tenants IS 'Tenant registry (control plane). One row per customer company. Drives TenantRoutingDataSource resolution.';
COMMENT ON COLUMN tenants.db_name IS 'Physical PostgreSQL database name housing this tenant''s isolated business data (products, categories, stock movements).';
COMMENT ON COLUMN tenants.status IS 'Tenant lifecycle state machine — see Tenant.java ensureTransition() for valid transitions.';

-- Soft-delete-aware uniqueness: a churned/deleted tenant's slug, company
-- code, email, admin email, and admin username all become available for
-- reuse by a future signup. A plain UNIQUE constraint would permanently
-- block reuse since the row is never physically removed.
CREATE UNIQUE INDEX uk_tenants_slug           ON tenants (slug)           WHERE deleted = FALSE;
CREATE UNIQUE INDEX uk_tenants_company_code   ON tenants (company_code)  WHERE deleted = FALSE;
CREATE UNIQUE INDEX uk_tenants_email          ON tenants (email)         WHERE deleted = FALSE;
CREATE UNIQUE INDEX uk_tenants_admin_email    ON tenants (admin_email)   WHERE deleted = FALSE;
CREATE UNIQUE INDEX uk_tenants_admin_username ON tenants (admin_username) WHERE deleted = FALSE;

-- db_name has no legitimate reuse case (it's an internal, system-generated
-- identifier, never re-derived to collide) — a plain unique index is fine.
CREATE UNIQUE INDEX uk_tenants_db_name ON tenants (db_name);

-- Composite index: the platform-admin tenant list screen filters/sorts by
-- status and excludes deleted rows in virtually every query.
CREATE INDEX idx_tenants_status_deleted ON tenants (status, deleted);
CREATE INDEX idx_tenants_created_at     ON tenants (created_at DESC);
CREATE INDEX idx_tenants_shard_id       ON tenants (shard_id);

-- =====================================================================
-- USERS — centralized identity (control plane). Every user, across every
-- tenant, lives here. tenant_id scopes each user to their company;
-- uniqueness of email/username is scoped PER TENANT, not globally, since
-- two unrelated companies may legitimately reuse the same address.
-- =====================================================================
CREATE TABLE users
(
    id          VARCHAR(36)  NOT NULL,
    tenant_id   VARCHAR(36)  NOT NULL,

    email       VARCHAR(255) NOT NULL,
    username    VARCHAR(255) NOT NULL,
    password    VARCHAR(255) NOT NULL,   -- BCrypt hash only

    first_name  VARCHAR(150) NOT NULL,
    last_name   VARCHAR(150) NOT NULL,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(64)  NOT NULL,
    updated_at  TIMESTAMPTZ,
    updated_by  VARCHAR(64),
      version     BIGINT       NOT NULL DEFAULT 0,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE,

    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT fk_users_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE CASCADE
);

COMMENT ON TABLE users IS 'Centralized identity (control plane). One row per user, scoped to a tenant via tenant_id.';

-- Soft-delete-aware, per-tenant uniqueness — a deactivated employee's
-- username/email becomes available for reuse within the SAME tenant;
-- unrelated tenants were never in each other's uniqueness scope anyway.
CREATE UNIQUE INDEX uk_users_tenant_email    ON users (tenant_id, email)    WHERE deleted = FALSE;
CREATE UNIQUE INDEX uk_users_tenant_username ON users (tenant_id, username) WHERE deleted = FALSE;

-- Every tenant-scoped user query (login, listing, lookups) filters by
-- tenant_id + deleted together — a composite index serves both far
-- better than two separate single-column indexes.
CREATE INDEX idx_users_tenant_deleted ON users (tenant_id, deleted);


-- =====================================================================
-- USER_ROLES — many-to-many junction (a user may hold several roles).
-- =====================================================================
CREATE TABLE user_roles
(
    user_id VARCHAR(36) NOT NULL,
    role    VARCHAR(50) NOT NULL,

    CONSTRAINT pk_user_roles PRIMARY KEY (user_id, role),  -- composite PK doubles as the "no duplicate role" guarantee
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_user_roles_role CHECK (role IN (
        'ROLE_PLATFORM_ADMIN', 'ROLE_COMPANY_ADMIN', 'ROLE_ADMINISTRATOR', 'ROLE_USER', 'ROLE_SALES_OPERATOR'
    ))
);

COMMENT ON TABLE user_roles IS 'Many-to-many: a user may hold multiple roles (Set<UserRole> in the domain model).';

CREATE INDEX idx_user_roles_user ON user_roles (user_id);


CREATE TABLE platform_users
(
    id          VARCHAR(36)  NOT NULL,
    username    VARCHAR(255) NOT NULL,
    email       VARCHAR(255) NOT NULL,
    password    VARCHAR(255) NOT NULL,
    first_name      VARCHAR(150) NOT NULL,
    last_name       VARCHAR(150) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(64)  NOT NULL,
    updated_at  TIMESTAMPTZ,
    updated_by  VARCHAR(64),
      version     BIGINT       NOT NULL DEFAULT 0,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_platform_users PRIMARY KEY (id)
);
COMMENT ON TABLE platform_users IS 'Platform-level operators (mall-management). Tenant-independent by design — see controlplane.platform module.';

CREATE UNIQUE INDEX uk_platform_users_username ON platform_users (username) WHERE deleted = FALSE;
CREATE UNIQUE INDEX uk_platform_users_email    ON platform_users (email)    WHERE deleted = FALSE;

CREATE TABLE platform_user_roles
(
    platform_user_id VARCHAR(36) NOT NULL,
    role             VARCHAR(50) NOT NULL,
    PRIMARY KEY (platform_user_id, role),
    CONSTRAINT fk_platform_user_roles_user FOREIGN KEY (platform_user_id) REFERENCES platform_users (id) ON DELETE CASCADE,
    CONSTRAINT ck_platform_user_roles_role CHECK (role IN ('ROLE_PLATFORM_ADMIN', 'ROLE_PLATFORM_SUPPORT', 'ROLE_PLATFORM_BILLING', 'ROLE_PLATFORM_AUDITOR'))
);
CREATE INDEX idx_platform_user_roles_user ON platform_user_roles (platform_user_id);