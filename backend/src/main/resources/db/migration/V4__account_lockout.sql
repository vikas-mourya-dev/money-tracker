-- Temporary lockout after repeated failed logins.
ALTER TABLE users ADD COLUMN locked_until TIMESTAMPTZ;
