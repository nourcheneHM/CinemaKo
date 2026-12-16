-- The website is now in French by default. Until now the language had no effect, so 'en' was never a choice
ALTER TABLE users ALTER COLUMN language SET DEFAULT 'fr';
UPDATE users SET language = 'fr' WHERE language = 'en';

ALTER TABLE users ADD COLUMN theme VARCHAR(6) NOT NULL DEFAULT 'system' CHECK (theme IN ('system', 'light', 'dark'));
