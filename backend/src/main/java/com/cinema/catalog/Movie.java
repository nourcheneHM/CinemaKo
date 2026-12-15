package com.cinema.catalog;

import jakarta.persistence.Entity;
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

	Long getId() {
		return id;
	}

	void update(MovieRequest request) {
		title = request.title();
		description = request.description();
		genre = request.genre();
		durationMinutes = request.durationMinutes();
		posterUrl = request.posterUrl();
		trailerUrl = request.trailerUrl();
	}

}
