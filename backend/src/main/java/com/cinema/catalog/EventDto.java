package com.cinema.catalog;

import java.math.BigDecimal;
import java.time.Instant;

/** The last four are null for an event outside the halls, which has no seats to book. */
record EventDto(Long id, String title, String description, String imageUrl, Long hallId, String hallName,
		Instant startsAt, Integer durationMinutes, BigDecimal basePrice, Long movieId, Long showtimeId) {
}
