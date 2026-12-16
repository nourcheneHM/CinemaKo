package com.cinema.catalog;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "movies")
class Movie {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String title;

	private String description;

	private String genre;

	private int durationMinutes;

	private String posterUrl;

	private String trailerUrl;

	private LocalDate releaseDate;

	private Long tmdbId;

	@Enumerated(EnumType.STRING)
	private Mood[] moods = {};

	/** When TMDB was last asked for pictures, or null if it should be asked again. */
	private Instant artworkCheckedAt;

	/** Null for real films. Set on the hidden film that sells the seats of an event. */
	private Long eventId;

	Long getId() {
		return id;
	}

	String getTitle() {
		return title;
	}

	Long getTmdbId() {
		return tmdbId;
	}

	/** Called with an event that takes place in a hall, so it has a length. */
	void update(Long eventId, EventRequest event) {
		this.eventId = eventId;
		title = event.title();
		description = event.description();
		genre = "Event";
		durationMinutes = event.durationMinutes();
		posterUrl = event.imageUrl();
	}

	void update(MovieRequest request) {
		if (!request.title().equals(title) || !Objects.equals(request.tmdbId(), tmdbId)) {
			artworkCheckedAt = null;
		}
		title = request.title();
		description = request.description();
		genre = request.genre();
		durationMinutes = request.durationMinutes();
		posterUrl = request.posterUrl();
		trailerUrl = request.trailerUrl();
		releaseDate = request.releaseDate();
		tmdbId = request.tmdbId();
		moods = request.moods() == null ? new Mood[0] : request.moods().toArray(Mood[]::new);
	}

}
