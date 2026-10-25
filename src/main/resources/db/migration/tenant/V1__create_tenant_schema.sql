-- =====================================================================
-- TENANT DATABASE (Data Plane) — FINAL, complete migration
--
-- Runs ONCE per tenant, on-demand, via JdbcTenantProvisioningAdapter
-- .migrateSchema() during tenant provisioning:
--     Flyway.configure().dataSource(tenantDataSource)
--           .locations("classpath:db/migration/tenant").load().migrate();
--
-- NEVER runs via Spring Boot's auto-configured Flyway (that instance is
-- scoped to db/migration/common only — see application.yaml
-- spring.flyway.locations).
--
-- Contains: business/domain data only. No identity data lives here —
-- users/roles are centralized in the master database.
--
-- tenant_id column on every table: NOT a routing mechanism (physical
-- DB-per-tenant isolation already guarantees that) — it exists purely as
-- a second, independent line of defense. It is populated automatically
-- by Hibernate via the @TenantId annotation (see BaseEntity /
-- SpringCurrentTenantIdentifierResolver), which also adds an automatic
-- "WHERE tenant_id = ?" to every query Hibernate generates for these
-- entities. Application code never sets this field manually.
--
-- version column on every table: JPA @Version (optimistic locking) —
-- protects against lost updates when two requests edit the same row
-- concurrently.
-- =====================================================================


-- =====================================================================
-- CATEGORIES
-- =====================================================================
CREATE TABLE categories
(
    id          VARCHAR(36)    NOT NULL,
    tenant_id   VARCHAR(36)    NOT NULL,   -- @TenantId — auto-populated/auto-filtered by Hibernate; defense-in-depth only

    name        VARCHAR(255)   NOT NULL,
    description TEXT,

    version     BIGINT         NOT NULL DEFAULT 0,   -- @Version — optimistic locking, prevents lost updates

    created_at  TIMESTAMPTZ    NOT NULL,
    created_by  VARCHAR(64)    NOT NULL,
    updated_at  TIMESTAMPTZ,
    updated_by  VARCHAR(64),
    deleted     BOOLEAN        NOT NULL DEFAULT FALSE,

    CONSTRAINT pk_categories PRIMARY KEY (id)
);

COMMENT ON TABLE categories IS 'Product categories, isolated per-tenant (one physical database per tenant).';

-- Soft-delete-aware: a soft-deleted category's name becomes reusable
-- within this tenant. A plain UNIQUE(name) would permanently block reuse.
CREATE UNIQUE INDEX uk_categories_name ON categories (name) WHERE deleted = FALSE;

-- Every tenant-scoped listing/lookup filters by (tenant_id, deleted)
-- together — composite index serves both far better than two separates.
CREATE INDEX idx_categories_tenant_deleted ON categories (tenant_id, deleted);


-- =====================================================================
-- PRODUCTS
-- =====================================================================
CREATE TABLE products
(
    id              VARCHAR(36)     NOT NULL,
    tenant_id       VARCHAR(36)     NOT NULL,   -- @TenantId

    name            VARCHAR(255)    NOT NULL,
    reference       VARCHAR(255)    NOT NULL,
    description     TEXT,

    alert_threshold INTEGER         NOT NULL,
    price           NUMERIC(19, 2)  NOT NULL,   -- mapped to the Money value object (Class 22) via MoneyConverter

    category_id     VARCHAR(36),

    version         BIGINT          NOT NULL DEFAULT 0,

    created_at      TIMESTAMPTZ     NOT NULL,
    created_by      VARCHAR(64)     NOT NULL,
    updated_at      TIMESTAMPTZ,
    updated_by      VARCHAR(64),
    deleted         BOOLEAN         NOT NULL DEFAULT FALSE,

    CONSTRAINT pk_products PRIMARY KEY (id),
    CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE SET NULL,
    CONSTRAINT ck_products_price_gte_zero CHECK (price >= 0),
    CONSTRAINT ck_products_alert_threshold_gte_zero CHECK (alert_threshold >= 0)
);

COMMENT ON TABLE products IS 'Product catalog, isolated per-tenant.';
COMMENT ON COLUMN products.reference IS 'Tenant-facing SKU/reference code — unique within the tenant while active (see uk_products_tenant_reference).';
COMMENT ON COLUMN products.price IS 'Always non-negative — enforced both at the application layer (Money value object) and here (CHECK constraint) as defense-in-depth.';

-- Soft-delete-aware: a discontinued product's SKU/reference can be reused
-- for a new product within this same tenant.
CREATE UNIQUE INDEX uk_products_tenant_reference ON products (tenant_id, reference) WHERE deleted = FALSE;

CREATE INDEX idx_products_tenant_deleted ON products (tenant_id, deleted);
CREATE INDEX idx_products_category       ON products (category_id);


-- =====================================================================
-- STOCK MOVEMENTS
-- Immutable, append-only ledger — rows are never updated or deleted after
-- insert (not even soft-deleted; correcting a mistake means inserting a
-- new, opposite-direction entry via reversal_of_movement_id, so the full
-- history stays truthful and auditable). See StockMovement.reverse() and
-- ReverseStockMovementService.
-- =====================================================================
CREATE TABLE stock_movements
(
    id          VARCHAR(36)  NOT NULL,
    tenant_id   VARCHAR(36)  NOT NULL,   -- @TenantId

    type_mvt    VARCHAR(50)  NOT NULL,   -- IN | OUT — see StockMovementType
    quantity    INTEGER      NOT NULL,
    date_mvt    DATE         NOT NULL,
    comment     TEXT,

    product_id  VARCHAR(36)  NOT NULL,

    -- Client-supplied, one per logical request. Lets CreateStockMovementService
    -- / ReverseStockMovementService detect "this exact request already
    -- succeeded" on a retry (timeout, network blip) and return the original
    -- result instead of creating a duplicate movement.
    idempotency_key         VARCHAR(100) NOT NULL,

    -- Null for a normal movement. Set only on a movement that exists to
    -- correct a previous one — points at the id of the movement it corrects.
    reversal_of_movement_id VARCHAR(36),

    version     BIGINT       NOT NULL DEFAULT 0,

    created_at  TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(64)  NOT NULL,
    updated_at  TIMESTAMPTZ,
    updated_by  VARCHAR(64),
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE,

    CONSTRAINT pk_stock_movements PRIMARY KEY (id),
    CONSTRAINT fk_stock_movements_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
    CONSTRAINT fk_stock_movements_reversal_of FOREIGN KEY (reversal_of_movement_id) REFERENCES stock_movements (id),
    CONSTRAINT ck_stock_movements_type CHECK (type_mvt IN ('IN', 'OUT')),
    CONSTRAINT ck_stock_movements_quantity_positive CHECK (quantity > 0)  -- direction carried by type_mvt; quantity is always a positive magnitude
);

COMMENT ON TABLE stock_movements IS 'Inbound/outbound stock ledger entries per product, isolated per-tenant. Availability is derived: SUM(IN) - SUM(OUT). See ProductRepository.findByIdForUpdate() for the pessimistic-lock guard against negative stock under concurrent writes.';

CREATE INDEX idx_stock_movements_tenant_deleted ON stock_movements (tenant_id, deleted);
CREATE INDEX idx_stock_movements_product        ON stock_movements (product_id);
CREATE UNIQUE INDEX uk_stock_movements_idempotency_key ON stock_movements (idempotency_key);
CREATE UNIQUE INDEX uk_stock_movements_reversal_of ON stock_movements (reversal_of_movement_id)
    WHERE reversal_of_movement_id IS NOT NULL;
CREATE INDEX idx_stock_movements_date           ON stock_movements (date_mvt DESC);

-- Speeds up the availableQuantity() aggregation query (SUM by product_id,
-- filtered to non-deleted rows) — this runs on every stock-movement write
-- (pessimistic-lock check) and every product read (ProductResponse.availableQuantity).
CREATE INDEX idx_stock_movements_product_deleted ON stock_movements (product_id, deleted);