-- V11 Migration: Add soft-delete deleted_at column and index to inventory_items (Oracle)

ALTER TABLE inventory_items ADD (
    deleted_at TIMESTAMP
);

CREATE INDEX idx_inv_deleted_at ON inventory_items(deleted_at);
