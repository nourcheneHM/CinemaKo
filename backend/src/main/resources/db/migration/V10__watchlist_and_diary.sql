-- What someone noted about a film, for their own eyes only. Public opinions are in reviews.
CREATE TABLE film_notes (
    user_id      BIGINT  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    movie_id     BIGINT  NOT NULL REFERENCES movies (id) ON DELETE CASCADE,
    on_watchlist BOOLEAN NOT NULL DEFAULT FALSE,
    stars        INT CHECK (stars BETWEEN 1 AND 5),
    PRIMARY KEY (user_id, movie_id)
);
