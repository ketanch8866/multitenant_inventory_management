-- Test-only tenant migration that stands in for "a migration that comes after the real ones": it lives outside
-- db/migration/tenant, so it never reaches a real tenant database. The migrator integration test adds this folder as
-- a second Flyway location. The number is far above any real version so the two never collide.
CREATE TABLE it_dummy
(
    id INTEGER NOT NULL,
    CONSTRAINT pk_it_dummy PRIMARY KEY (id)
);
