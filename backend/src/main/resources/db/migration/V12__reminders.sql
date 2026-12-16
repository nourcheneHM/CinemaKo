-- When each reminder was handed over for sending, so that it goes out once
ALTER TABLE bookings ADD COLUMN reminded_24h_at TIMESTAMPTZ;
ALTER TABLE bookings ADD COLUMN reminded_2h_at TIMESTAMPTZ;
