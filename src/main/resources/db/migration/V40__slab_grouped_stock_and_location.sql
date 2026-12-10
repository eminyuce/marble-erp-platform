-- V33: Grouped Slab Stock Quantity (piece_count), Stock Location (Factory vs Workshop), and Stone Type

ALTER TABLE slabs ADD COLUMN IF NOT EXISTS piece_count INTEGER NOT NULL DEFAULT 1;
ALTER TABLE slabs ADD COLUMN IF NOT EXISTS stock_location_id BIGINT REFERENCES stock_locations(id);
ALTER TABLE slabs ADD COLUMN IF NOT EXISTS stone_type VARCHAR(100);

CREATE INDEX IF NOT EXISTS idx_slabs_location_status ON slabs (stock_location_id, status);

-- Backfill stone_type from source block where missing
UPDATE slabs s
SET stone_type = b.stone_type
FROM blocks b
WHERE s.block_id = b.id
  AND s.stone_type IS NULL
  AND b.stone_type IS NOT NULL;

-- Backfill existing slabs to Factory Slab Stock Yard where location is not set
UPDATE slabs
SET stock_location_id = (
    SELECT id FROM stock_locations
    WHERE location_type = 'SLAB_STOCK_YARD'
    ORDER BY id ASC
    LIMIT 1
)
WHERE stock_location_id IS NULL;

-- Ensure any blocks already in cutting (IN_PROCESS / SAWING) are no longer attached to Factory Block Yard
UPDATE blocks
SET current_location_id = NULL
WHERE status IN ('IN_PROCESS', 'SAWING')
  AND current_location_id IN (
      SELECT id FROM stock_locations WHERE location_type = 'FACTORY_BLOCK_YARD'
  );
