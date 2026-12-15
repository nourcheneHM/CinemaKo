-- The other half of a couple seat. Both seats point at each other.
ALTER TABLE seats ADD COLUMN pair_id BIGINT UNIQUE REFERENCES seats (id) CHECK (pair_id <> id);

-- Seats 1-2, 3-4, ... of each couple row
UPDATE seats s
SET pair_id = p.id
FROM seats p
WHERE s.type = 'COUPLE' AND p.type = 'COUPLE'
  AND p.hall_id = s.hall_id AND p.row_label = s.row_label
  AND p.number = CASE WHEN s.number % 2 = 1 THEN s.number + 1 ELSE s.number - 1 END;

-- Set when the ticket is scanned at the entrance
ALTER TABLE bookings ADD COLUMN ticket_used_at TIMESTAMPTZ;
