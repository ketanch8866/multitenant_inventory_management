-- =====================================================================
-- TENANT_DB_CREDENTIALS, part 2: a password rotation that cannot lock a tenant out.
--
-- Changing a password touches two systems, the role in PostgreSQL and this row, and no transaction spans both. If the
-- process died between the two steps, the stored password would be wrong and the tenant locked out. So the new
-- password is written here first, as pending; the role is then changed to it; then it is promoted to be the password.
-- At every crash point the pending value is the one the role has or is about to have, so repeating the role change with
-- it and promoting always ends in a working state. While a value is pending nobody is given a connection: which of the
-- two passwords works is not known until the rotation has been finished.
-- =====================================================================
ALTER TABLE tenant_db_credentials
    ADD COLUMN pending_password_cipher BYTEA,
    ADD COLUMN pending_key_id          VARCHAR(32),
    ADD CONSTRAINT ck_tenant_db_credentials_pending_pair
        CHECK ((pending_password_cipher IS NULL) = (pending_key_id IS NULL));

COMMENT ON COLUMN tenant_db_credentials.pending_password_cipher IS 'The password a rotation is moving to, encrypted like password_cipher. Null when no rotation is under way.';

-- The scheduled rotation asks for the oldest passwords first.
CREATE INDEX idx_tenant_db_credentials_age ON tenant_db_credentials ((COALESCE(rotated_at, created_at)));
