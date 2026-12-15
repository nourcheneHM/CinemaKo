-- Invoice numbers run without gaps, in the order bookings are paid
ALTER TABLE bookings ADD COLUMN invoice_number BIGINT UNIQUE;
ALTER TABLE bookings ADD COLUMN paid_at TIMESTAMPTZ;
-- First declined card, so the customer gets one email about it and not one per attempt
ALTER TABLE bookings ADD COLUMN payment_failed_at TIMESTAMPTZ;

-- Bookings paid before invoices existed
UPDATE bookings b
SET invoice_number = n.number, paid_at = b.created_at
FROM (SELECT id, row_number() OVER (ORDER BY id) AS number FROM bookings WHERE status = 'PAID') n
WHERE n.id = b.id;
