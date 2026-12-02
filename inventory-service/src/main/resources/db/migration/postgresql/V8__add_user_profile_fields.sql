-- V8 Migration: Add Full Name and Email fields to Users table for User Management & Self-Service Profile

ALTER TABLE users ADD COLUMN IF NOT EXISTS full_name VARCHAR(255);
ALTER TABLE users ADD COLUMN IF NOT EXISTS email VARCHAR(255);

UPDATE users SET full_name = 'Administrator', email = 'admin@smartinventory.com' WHERE username = 'admin' AND full_name IS NULL;
UPDATE users SET full_name = 'Inventory Manager', email = 'manager@smartinventory.com' WHERE username = 'manager' AND full_name IS NULL;
UPDATE users SET full_name = 'Entry Operator', email = 'operator@smartinventory.com' WHERE username = 'operator' AND full_name IS NULL;
UPDATE users SET full_name = 'System Viewer', email = 'viewer@smartinventory.com' WHERE username = 'viewer' AND full_name IS NULL;

CREATE INDEX IF NOT EXISTS idx_users_email ON users(email);
