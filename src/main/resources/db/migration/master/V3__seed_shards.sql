-- -- Registers TWO shards — two genuinely separate Postgres servers (two
-- -- Docker containers on different ports here in local dev; two different
-- -- physical hosts in production). New tenants will be distributed across
-- -- both by the least-loaded shard-selection strategy.
-- --
-- -- gen_random_uuid() requires PostgreSQL 13+.
-- INSERT INTO shards (id, shard_key, host, port, status, max_tenants, current_tenant_count,
--                     created_at, created_by, version, deleted)
-- VALUES
--     (gen_random_uuid()::text, 'shard-01', 'localhost', 5433,
--      'ACTIVE', 200, 0, now(), 'system:migration', 0, false),
--     (gen_random_uuid()::text, 'shard-02', 'localhost', 5434,
--      'ACTIVE', 200, 0, now(), 'system:migration', 0, false);


-- Registers TWO shards — two genuinely separate Postgres servers (two
-- Docker containers here in local dev; two different physical hosts in
-- production). New tenants will be distributed across both by the
-- least-loaded shard-selection strategy.
--
-- IMPORTANT: host/port here assume the APP ITSELF also runs inside the
-- same Docker network (docker-compose "app" service) — containers reach
-- each other by SERVICE NAME on their INTERNAL port (5432), never
-- "localhost" and never the host-mapped port (5433/5434 are only for
-- reaching these containers from your Windows host, e.g. via DBeaver).
--
-- If you switch back to running the app via IntelliJ directly on Windows
-- (outside Docker), these rows need updating instead:
--   UPDATE shards SET host = 'localhost', port = 5433 WHERE shard_key = 'shard-01';
--   UPDATE shards SET host = 'localhost', port = 5434 WHERE shard_key = 'shard-02';
-- The two workflows are not simultaneously valid — whichever way you're
-- NOT running the app from currently needs its shard hosts flipped.
--
-- gen_random_uuid() requires PostgreSQL 13+.
INSERT INTO shards (id, shard_key, host, port, status, max_tenants, current_tenant_count,
                    created_at, created_by, version, deleted)
VALUES
    (gen_random_uuid()::text, 'shard-01', 'postgres-shard01', 5432,
     'ACTIVE', 200, 0, now(), 'system:migration', 0, false),
    (gen_random_uuid()::text, 'shard-02', 'postgres-shard02', 5432,
     'ACTIVE', 200, 0, now(), 'system:migration', 0, false);