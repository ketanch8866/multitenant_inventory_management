-- Test-only tenant migration that stands in for "the next real migration": lives outside db/migration/tenant, so
-- it never reaches a real tenant database. The migrator integration test adds it as a second Flyway location.
CREATE TABLE it_dummy
(
    id INTEGER NOT NULL,
    CONSTRAINT pk_it_dummy PRIMARY KEY (id)
);
