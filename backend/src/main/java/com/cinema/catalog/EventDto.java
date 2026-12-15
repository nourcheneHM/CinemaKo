package com.cinema.catalog;

import java.time.Instant;

record EventDto(Long id, String title, String description, String imageUrl, Long hallId, String hallName,
		Instant startsAt) {
}
