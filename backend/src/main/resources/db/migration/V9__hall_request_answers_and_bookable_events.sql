ALTER TABLE hall_requests DROP CONSTRAINT hall_requests_status_check;
ALTER TABLE hall_requests ADD CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'));
-- What the cinema told the customer with its answer
ALTER TABLE hall_requests ADD COLUMN admin_note VARCHAR(1000);

-- An event in a hall is sold like a film: this hidden film and its one showtime carry the seats, tickets and emails
ALTER TABLE movies ADD COLUMN event_id BIGINT UNIQUE REFERENCES events (id);
