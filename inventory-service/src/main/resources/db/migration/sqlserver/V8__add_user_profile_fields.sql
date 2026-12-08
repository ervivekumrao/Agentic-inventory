-- V8 Migration: Add Full Name and Email fields to Users table for SQL Server

ALTER TABLE users ADD full_name NVARCHAR(255);
ALTER TABLE users ADD email NVARCHAR(255);
GO

UPDATE users SET full_name = N'Administrator', email = N'admin@smartinventory.com' WHERE username = N'admin';
UPDATE users SET full_name = N'Inventory Manager', email = N'manager@smartinventory.com' WHERE username = N'manager';
UPDATE users SET full_name = N'Entry Operator', email = N'operator@smartinventory.com' WHERE username = N'operator';
UPDATE users SET full_name = N'System Viewer', email = N'viewer@smartinventory.com' WHERE username = N'viewer';
GO

CREATE INDEX idx_users_email ON users(email);
GO

