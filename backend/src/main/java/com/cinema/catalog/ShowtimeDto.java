package com.cinema.catalog;

import java.math.BigDecimal;
import java.time.Instant;

record ShowtimeDto(Long id, Long movieId, String movieTitle, Long hallId, String hallName, Instant startsAt,
		BigDecimal basePrice) {
}
