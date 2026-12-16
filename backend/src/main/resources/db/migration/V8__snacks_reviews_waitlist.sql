CREATE TABLE snacks (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(100)   NOT NULL,
    description VARCHAR(300)   NOT NULL,
    kind        VARCHAR(20)    NOT NULL CHECK (kind IN ('SNACK', 'COMBO')),
    price       NUMERIC(10, 2) NOT NULL CHECK (price > 0),
    image_url   VARCHAR(500),
    available   BOOLEAN        NOT NULL DEFAULT TRUE
);

-- Name and price as they were when ordered, so old invoices and tickets survive changes to the menu
CREATE TABLE booking_snacks (
    booking_id BIGINT         NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    snack_id   BIGINT REFERENCES snacks (id) ON DELETE SET NULL,
    name       VARCHAR(100)   NOT NULL,
    price      NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    quantity   INT            NOT NULL CHECK (quantity > 0),
    points     INT            NOT NULL CHECK (points >= 0), -- loyalty points spent on this line
    CHECK ((points > 0) = (price = 0))
);
CREATE INDEX ON booking_snacks (booking_id);
CREATE INDEX ON booking_snacks (snack_id);

-- Given on payment, only when there are snacks to pick up
ALTER TABLE bookings ADD COLUMN pickup_code VARCHAR(6) UNIQUE;
ALTER TABLE bookings ADD COLUMN snacks_collected_at TIMESTAMPTZ;

CREATE TABLE reviews (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    movie_id   BIGINT        NOT NULL REFERENCES movies (id) ON DELETE CASCADE,
    user_id    BIGINT        NOT NULL REFERENCES users (id),
    stars      INT           NOT NULL CHECK (stars BETWEEN 1 AND 5),
    text       VARCHAR(2000) NOT NULL,
    hidden     BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (movie_id, user_id)
);
CREATE INDEX ON reviews (user_id);

-- The order of the ids is the order of the queue
CREATE TABLE waitlist (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    showtime_id BIGINT NOT NULL REFERENCES showtimes (id) ON DELETE CASCADE,
    user_id     BIGINT NOT NULL REFERENCES users (id),
    notified_at TIMESTAMPTZ, -- null while waiting
    UNIQUE (showtime_id, user_id)
);
CREATE INDEX ON waitlist (user_id);

INSERT INTO snacks (name, description, kind, price, image_url) VALUES
('Salted popcorn', 'A large bucket, popped just before the film.', 'SNACK', 6.00, '/snacks/popcorn.svg'),
('Nachos and cheese', 'Warm corn chips with a cheese dip.', 'SNACK', 8.50, '/snacks/nachos.svg'),
('Soft drink', 'Half a litre of cola, orange or lemon.', 'SNACK', 4.00, '/snacks/drink.svg'),
('Solo combo', 'One popcorn and one soft drink.', 'COMBO', 9.00, '/snacks/solo.svg'),
('Duo combo', 'One popcorn to share and two soft drinks.', 'COMBO', 12.50, '/snacks/duo.svg');
