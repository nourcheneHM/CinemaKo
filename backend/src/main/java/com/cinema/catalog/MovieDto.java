package com.cinema.catalog;

record MovieDto(Long id, String title, String description, String genre, int durationMinutes, String posterUrl,
		String trailerUrl) {
}
