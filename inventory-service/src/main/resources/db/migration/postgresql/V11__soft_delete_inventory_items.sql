-- V11 Migration: Add soft-delete deleted_at column and index to inventory_items (PostgreSQL)

ALTER TABLE inventory_items ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP;
CREATE INDEX IF NOT EXISTS idx_inv_deleted_at ON inventory_items(deleted_at);
