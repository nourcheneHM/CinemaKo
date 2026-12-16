package com.cinema.catalog;

import java.time.LocalDate;

/** eventId is null for films, see Movie. posterUrl is the admin's own picture. The image ids are the TMDB pictures, served at /api/movies/images/{id}. */
record MovieDto(Long id, String title, String description, String genre, int durationMinutes, String posterUrl,
		String trailerUrl, LocalDate releaseDate, Long tmdbId, Long posterImageId, Long backdropImageId,
		Long eventId, Mood[] moods) {
}
