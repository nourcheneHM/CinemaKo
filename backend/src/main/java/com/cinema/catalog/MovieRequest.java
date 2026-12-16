package com.cinema.catalog;

import java.time.LocalDate;
import java.util.Set;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// https only: these end up in links and embeds, where a javascript: URL would run
record MovieRequest(@NotBlank @Size(max = 200) String title,
		@NotBlank @Size(max = 5000) String description,
		@NotBlank @Size(max = 50) String genre,
		@Min(1) @Max(600) int durationMinutes,
		@Pattern(regexp = "https://\\S+") @Size(max = 500) String posterUrl,
		@Pattern(regexp = "https://\\S+") @Size(max = 500) String trailerUrl,
		LocalDate releaseDate,
		@Positive Long tmdbId,
		Set<@NotNull Mood> moods) {
}
