-- Update seeded user emails from @smartinventory.com to @agenticinventory.com
UPDATE users SET email = REPLACE(CAST(email AS NVARCHAR(MAX)), '@smartinventory.com', '@agenticinventory.com') WHERE email LIKE '%@smartinventory.com';
