CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         VARCHAR(254) NOT NULL UNIQUE CHECK (email = lower(email)),
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('CUSTOMER', 'ADMIN')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE movies (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title            VARCHAR(200) NOT NULL,
    description      TEXT         NOT NULL,
    genre            VARCHAR(50)  NOT NULL,
    duration_minutes INT          NOT NULL CHECK (duration_minutes > 0),
    poster_url       VARCHAR(500),
    trailer_url      VARCHAR(500)
);

CREATE TABLE halls (
    id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
);

-- Position in metres, screen centre at x=0, z=0: x = left/right, y = floor height, z = distance from the screen
CREATE TABLE seats (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    hall_id   BIGINT           NOT NULL REFERENCES halls (id),
    row_label VARCHAR(3)       NOT NULL,
    number    INT              NOT NULL CHECK (number > 0),
    type      VARCHAR(20)      NOT NULL CHECK (type IN ('STANDARD', 'VIP', 'COUPLE', 'WHEELCHAIR')),
    x         DOUBLE PRECISION NOT NULL,
    y         DOUBLE PRECISION NOT NULL,
    z         DOUBLE PRECISION NOT NULL,
    UNIQUE (hall_id, row_label, number)
);

CREATE TABLE showtimes (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    movie_id   BIGINT         NOT NULL REFERENCES movies (id),
    hall_id    BIGINT         NOT NULL REFERENCES halls (id),
    starts_at  TIMESTAMPTZ    NOT NULL,
    base_price NUMERIC(10, 2) NOT NULL CHECK (base_price >= 0),
    UNIQUE (hall_id, starts_at)
);
CREATE INDEX ON showtimes (movie_id, starts_at);
CREATE INDEX ON showtimes (starts_at);

CREATE TABLE bookings (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id           BIGINT         NOT NULL REFERENCES users (id),
    showtime_id       BIGINT         NOT NULL REFERENCES showtimes (id),
    status            VARCHAR(20)    NOT NULL CHECK (status IN ('HELD', 'PAID', 'CANCELLED', 'REFUNDED')),
    hold_expires_at   TIMESTAMPTZ,
    total             NUMERIC(10, 2) NOT NULL CHECK (total >= 0),
    stripe_session_id VARCHAR(255) UNIQUE,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CHECK (status <> 'HELD' OR hold_expires_at IS NOT NULL),
    UNIQUE (id, showtime_id) -- target of the composite key in booking_seats
);
CREATE INDEX ON bookings (user_id);
CREATE INDEX ON bookings (showtime_id);
CREATE INDEX ON bookings (hold_expires_at) WHERE status = 'HELD';

-- A row here means the seat is taken: delete it to free the seat
CREATE TABLE booking_seats (
    booking_id  BIGINT         NOT NULL,
    showtime_id BIGINT         NOT NULL,
    seat_id     BIGINT         NOT NULL REFERENCES seats (id),
    price       NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    PRIMARY KEY (booking_id, seat_id),
    UNIQUE (showtime_id, seat_id),
    -- Guarantees the showtime here is the booking's own showtime
    FOREIGN KEY (booking_id, showtime_id) REFERENCES bookings (id, showtime_id) ON DELETE CASCADE
);
CREATE INDEX ON booking_seats (seat_id);

CREATE TABLE events (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title       VARCHAR(200) NOT NULL,
    description TEXT         NOT NULL,
    image_url   VARCHAR(500),
    hall_id     BIGINT REFERENCES halls (id),
    starts_at   TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ON events (starts_at);
CREATE INDEX ON events (hall_id);

CREATE TABLE hall_requests (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES users (id),
    hall_id     BIGINT      NOT NULL REFERENCES halls (id),
    starts_at   TIMESTAMPTZ NOT NULL,
    ends_at     TIMESTAMPTZ NOT NULL,
    guest_count INT         NOT NULL CHECK (guest_count > 0),
    message     TEXT,
    status      VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (ends_at > starts_at)
);
CREATE INDEX ON hall_requests (user_id);
CREATE INDEX ON hall_requests (hall_id);
