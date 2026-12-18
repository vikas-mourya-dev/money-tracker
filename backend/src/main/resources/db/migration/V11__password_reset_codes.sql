-- Password reset now uses a 6-digit code typed in the app; wrong tries are counted so it can't be guessed.
ALTER TABLE verification_tokens ADD COLUMN attempts INT NOT NULL DEFAULT 0;
