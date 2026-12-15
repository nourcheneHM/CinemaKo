ALTER TABLE movies ADD COLUMN release_date DATE;
-- Set by an admin when searching TMDB by title finds the wrong film
ALTER TABLE movies ADD COLUMN tmdb_id BIGINT;
-- Null until TMDB has been asked; the images are then kept here, so visitors never depend on TMDB
ALTER TABLE movies ADD COLUMN artwork_checked_at TIMESTAMPTZ;

CREATE TABLE movie_images (
    id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    movie_id BIGINT      NOT NULL REFERENCES movies (id) ON DELETE CASCADE,
    kind     VARCHAR(20) NOT NULL CHECK (kind IN ('POSTER', 'BACKDROP')),
    bytes    BYTEA       NOT NULL,
    UNIQUE (movie_id, kind)
);

INSERT INTO movies (title, description, genre, duration_minutes, trailer_url, release_date) VALUES
('Blade Runner 2049', 'A young blade runner unearths a secret that leads him to Rick Deckard, missing for thirty years.', 'Science fiction', 164, 'https://www.youtube.com/watch?v=gCcx85zbxz4', CURRENT_DATE + 10),
('Mad Max: Fury Road', 'Furiosa flees a desert tyrant with the help of a drifter named Max.', 'Action', 121, 'https://www.youtube.com/watch?v=hEJnMQG9ev8', CURRENT_DATE + 17),
('Parasite', 'A poor family schemes its way into the household of a wealthy one.', 'Thriller', 133, 'https://www.youtube.com/watch?v=5xH0HfJHsaY', CURRENT_DATE + 24);
