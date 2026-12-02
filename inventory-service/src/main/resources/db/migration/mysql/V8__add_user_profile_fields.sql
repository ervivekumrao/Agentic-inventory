-- V8 Migration: Add Full Name and Email fields to Users table for MySQL / MariaDB

ALTER TABLE users ADD COLUMN full_name VARCHAR(255);
ALTER TABLE users ADD COLUMN email VARCHAR(255);

UPDATE users SET full_name = 'Administrator', email = 'admin@smartinventory.com' WHERE username = 'admin';
UPDATE users SET full_name = 'Inventory Manager', email = 'manager@smartinventory.com' WHERE username = 'manager';
UPDATE users SET full_name = 'Entry Operator', email = 'operator@smartinventory.com' WHERE username = 'operator';
UPDATE users SET full_name = 'System Viewer', email = 'viewer@smartinventory.com' WHERE username = 'viewer';

CREATE INDEX idx_users_email ON users(email);
