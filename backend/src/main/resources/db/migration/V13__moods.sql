-- For the mood filter on the films page. An admin picks them in the film's form.
ALTER TABLE movies ADD COLUMN moods VARCHAR(20)[] NOT NULL DEFAULT '{}'
    CHECK (moods <@ ARRAY['DATE_NIGHT', 'FAMILY', 'THRILL', 'LAUGH', 'CRY']::VARCHAR[]);

UPDATE movies SET moods = CASE title
    WHEN 'Dune: Part Two' THEN ARRAY['DATE_NIGHT', 'THRILL']
    WHEN 'Inception' THEN ARRAY['DATE_NIGHT', 'THRILL']
    WHEN 'Interstellar' THEN ARRAY['DATE_NIGHT', 'CRY']
    WHEN 'Oppenheimer' THEN ARRAY['THRILL', 'CRY']
    WHEN 'Spider-Man: Across the Spider-Verse' THEN ARRAY['FAMILY', 'LAUGH']
    WHEN 'Blade Runner 2049' THEN ARRAY['THRILL']
    WHEN 'Mad Max: Fury Road' THEN ARRAY['THRILL']
    WHEN 'Parasite' THEN ARRAY['THRILL', 'LAUGH']
    ELSE moods END
WHERE event_id IS NULL;
