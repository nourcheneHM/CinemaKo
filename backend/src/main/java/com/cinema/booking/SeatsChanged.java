package com.cinema.booking;

/** Seats of this showtime were taken, paid or freed. Published inside the transaction, sent out after it commits. */
record SeatsChanged(Long showtimeId) {
}
