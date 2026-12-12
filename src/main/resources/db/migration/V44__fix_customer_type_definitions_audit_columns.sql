-- V44: Align audit columns with AuditableEntity.
-- V42 created customer_type_definitions.add_user_id and update_user_id as BIGINT.
-- Every other audited table, and the shared entity, store the user email in VARCHAR(128).
-- V42 and V43 are already applied in production. Do not edit them. A checksum change
-- would stop Flyway. This migration only adds a forward fix and keeps existing values.
-- Neither audit column has a foreign key, an index, a default, or a NOT NULL constraint.

ALTER TABLE customer_type_definitions
    ALTER COLUMN add_user_id TYPE VARCHAR(128) USING add_user_id::VARCHAR(128);

ALTER TABLE customer_type_definitions
    ALTER COLUMN update_user_id TYPE VARCHAR(128) USING update_user_id::VARCHAR(128);

-- V43 created supplier_payments, outgoing_checks, and supplier_cari_transactions with
-- created_at / created_by. The entities extend AuditableEntity, which maps
-- created_date, updated_date, add_user_id, and update_user_id. The old columns stay.

ALTER TABLE supplier_payments
    ADD COLUMN IF NOT EXISTS created_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS updated_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS add_user_id VARCHAR(128),
    ADD COLUMN IF NOT EXISTS update_user_id VARCHAR(128);

UPDATE supplier_payments
SET created_date = created_at,
    updated_date = COALESCE(updated_at, created_at),
    add_user_id = created_by,
    update_user_id = COALESCE(updated_by, created_by);

ALTER TABLE outgoing_checks
    ADD COLUMN IF NOT EXISTS created_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS updated_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS add_user_id VARCHAR(128),
    ADD COLUMN IF NOT EXISTS update_user_id VARCHAR(128);

UPDATE outgoing_checks
SET created_date = created_at,
    updated_date = COALESCE(updated_at, created_at),
    add_user_id = created_by,
    update_user_id = COALESCE(updated_by, created_by);

ALTER TABLE supplier_cari_transactions
    ADD COLUMN IF NOT EXISTS created_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS updated_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS add_user_id VARCHAR(128),
    ADD COLUMN IF NOT EXISTS update_user_id VARCHAR(128);

UPDATE supplier_cari_transactions
SET created_date = created_at,
    updated_date = COALESCE(updated_at, created_at),
    add_user_id = created_by,
    update_user_id = COALESCE(updated_by, created_by);
