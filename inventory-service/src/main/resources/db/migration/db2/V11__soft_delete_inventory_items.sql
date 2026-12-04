-- V11 Migration: Add soft-delete deleted_at column and index to inventory_items (IBM DB2)

ALTER TABLE inventory_items ADD COLUMN deleted_at TIMESTAMP;
CREATE INDEX idx_inv_deleted_at ON inventory_items(deleted_at);
