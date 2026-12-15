INSERT INTO halls (name) VALUES ('Grand Hall'), ('Studio');

-- Grand Hall: rows A-J, 14 seats, aisles after seats 4 and 10
INSERT INTO seats (hall_id, row_label, number, type, x, y, z)
SELECT h.id, chr(64 + r), n,
       CASE
           WHEN r = 1 AND n IN (1, 2, 13, 14) THEN 'WHEELCHAIR'
           WHEN r = 10 THEN 'COUPLE'
           WHEN r IN (7, 8) AND n BETWEEN 5 AND 10 THEN 'VIP'
           ELSE 'STANDARD'
       END,
       (n - 7.5) * 0.6 + CASE WHEN n <= 4 THEN -1.2 WHEN n >= 11 THEN 1.2 ELSE 0 END,
       (r - 1) * 0.35,
       5 + (r - 1) * 1.2
FROM halls h, generate_series(1, 10) r, generate_series(1, 14) n
WHERE h.name = 'Grand Hall';

-- Studio: rows A-F, 8 seats, no centre aisle
INSERT INTO seats (hall_id, row_label, number, type, x, y, z)
SELECT h.id, chr(64 + r), n,
       CASE
           WHEN r = 1 AND n IN (1, 8) THEN 'WHEELCHAIR'
           WHEN r = 6 THEN 'COUPLE'
           WHEN r = 5 AND n BETWEEN 3 AND 6 THEN 'VIP'
           ELSE 'STANDARD'
       END,
       (n - 4.5) * 0.6,
       (r - 1) * 0.3,
       3.5 + (r - 1) * 1.1
FROM halls h, generate_series(1, 6) r, generate_series(1, 8) n
WHERE h.name = 'Studio';

INSERT INTO movies (title, description, genre, duration_minutes, trailer_url) VALUES
('Dune: Part Two', 'Paul Atreides joins the Fremen to take revenge on those who destroyed his family.', 'Science fiction', 166, 'https://www.youtube.com/watch?v=Way9Dexny3w'),
('Inception', 'A thief who steals secrets from dreams is hired to plant an idea instead.', 'Science fiction', 148, 'https://www.youtube.com/watch?v=YoHD9XEInc0'),
('Interstellar', 'Explorers travel through a wormhole to find humanity a new home.', 'Adventure', 169, 'https://www.youtube.com/watch?v=zSWdZVtXT7E'),
('Oppenheimer', 'The physicist who led the creation of the atomic bomb faces its consequences.', 'Drama', 180, 'https://www.youtube.com/watch?v=uYPbbksJxIg'),
('Spider-Man: Across the Spider-Verse', 'Miles Morales crosses the multiverse and clashes with a society of Spider-People.', 'Animation', 140, 'https://www.youtube.com/watch?v=cqGjhVJWtEg');

-- Both halls, 3 slots a day, from tomorrow for 7 days. Slots are 3h30 apart so the longest film fits.
INSERT INTO showtimes (movie_id, hall_id, starts_at, base_price)
SELECT m.id, h.id, CURRENT_DATE + d + t.slot,
       CASE WHEN t.n = 0 THEN 9.00 ELSE 12.00 END
FROM generate_series(1, 7) d
CROSS JOIN (VALUES (0, TIME '14:00'), (1, TIME '17:30'), (2, TIME '21:00')) t (n, slot)
CROSS JOIN (SELECT id, row_number() OVER (ORDER BY id) AS n FROM halls) h
JOIN (SELECT id, row_number() OVER (ORDER BY id) - 1 AS n FROM movies) m
  ON m.n = (d + t.n + h.n * 2) % 5;
