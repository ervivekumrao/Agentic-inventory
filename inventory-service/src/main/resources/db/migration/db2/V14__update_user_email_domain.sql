-- Update seeded user emails from @smartinventory.com to @agenticinventory.com
UPDATE users SET email = REPLACE(email, '@smartinventory.com', '@agenticinventory.com') WHERE email LIKE '%@smartinventory.com';
