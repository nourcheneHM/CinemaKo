-- Everyone who registered before this stays able to book
ALTER TABLE users ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ALTER COLUMN email_verified SET DEFAULT FALSE;

ALTER TABLE users DROP CONSTRAINT users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('CUSTOMER', 'STAFF', 'ADMIN'));

-- The secret part of the address a calendar app subscribes to. Not hashed: it must be shown again, and it only gives
-- access to what is in this database anyway.
ALTER TABLE users ADD COLUMN calendar_token VARCHAR(64) UNIQUE;

ALTER TABLE account_tokens DROP CONSTRAINT account_tokens_purpose_check;
ALTER TABLE account_tokens ADD CONSTRAINT account_tokens_purpose_check
    CHECK (purpose IN ('RESET_PASSWORD', 'CHANGE_EMAIL', 'VERIFY_EMAIL'));

-- How often a code was used, and what is left on a gift card, is always counted from the HELD and PAID bookings.
-- So a hold that ends or a refund gives it back by itself.
CREATE TABLE promo_codes (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code       VARCHAR(20) NOT NULL UNIQUE CHECK (code = upper(code)),
    percent    INT CHECK (percent BETWEEN 1 AND 100),
    amount     NUMERIC(10, 2) CHECK (amount > 0),
    expires_on DATE, -- the last day it works
    max_uses   INT CHECK (max_uses > 0),
    CHECK ((percent IS NULL) <> (amount IS NULL))
);

CREATE TABLE gift_cards (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    buyer_id          BIGINT         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    amount            NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    recipient_email   VARCHAR(254), -- empty once the buyer deleted their account
    message           VARCHAR(300),
    stripe_session_id VARCHAR(255) UNIQUE,
    code              VARCHAR(20) UNIQUE,
    paid_at           TIMESTAMPTZ,
    CHECK ((code IS NULL) = (paid_at IS NULL)) -- no code before the payment
);
CREATE INDEX ON gift_cards (buyer_id);

-- total is the price after the promo code. gift_card_amount is the part of it a gift card pays; the rest is paid by card.
ALTER TABLE bookings
    ADD COLUMN promo_code_id    BIGINT REFERENCES promo_codes (id) ON DELETE SET NULL,
    ADD COLUMN promo_code       VARCHAR(20), -- stays on the invoice when the code is deleted
    ADD COLUMN promo_discount   NUMERIC(10, 2) NOT NULL DEFAULT 0 CHECK (promo_discount >= 0),
    ADD COLUMN gift_card_id     BIGINT REFERENCES gift_cards (id),
    ADD COLUMN gift_card_amount NUMERIC(10, 2) NOT NULL DEFAULT 0 CHECK (gift_card_amount >= 0),
    ADD CHECK (gift_card_amount <= total);
CREATE INDEX ON bookings (promo_code_id);
CREATE INDEX ON bookings (gift_card_id);
