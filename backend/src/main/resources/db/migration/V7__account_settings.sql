ALTER TABLE users ADD COLUMN name VARCHAR(100);
ALTER TABLE users ADD COLUMN phone VARCHAR(20);
ALTER TABLE users ADD COLUMN language VARCHAR(2) NOT NULL DEFAULT 'en' CHECK (language IN ('en', 'fr', 'ar'));
-- Every login token carries this number. Raising it ends all logins of the user.
ALTER TABLE users ADD COLUMN token_version INT NOT NULL DEFAULT 0;

-- One-time links sent by email. Only the hash is kept, so reading this table doesn't let anyone use a link.
CREATE TABLE account_tokens (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    purpose    VARCHAR(20)  NOT NULL CHECK (purpose IN ('RESET_PASSWORD', 'CHANGE_EMAIL')),
    token_hash VARCHAR(64)  NOT NULL UNIQUE,
    new_email  VARCHAR(254),
    expires_at TIMESTAMPTZ  NOT NULL,
    UNIQUE (user_id, purpose), -- a new link replaces the previous one
    CHECK ((purpose = 'CHANGE_EMAIL') = (new_email IS NOT NULL))
);
