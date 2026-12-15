package com.cinema.catalog;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A JPEG from TMDB. Never changed: a new picture gets a new id, so browsers can cache each one forever. */
@Entity
@Table(name = "movie_images")
class MovieImage {

	enum Kind { POSTER, BACKDROP }

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long movieId;

	@Enumerated(EnumType.STRING)
	private Kind kind;

	private byte[] bytes;

	protected MovieImage() {
	}

	MovieImage(Long movieId, Kind kind, byte[] bytes) {
		this.movieId = movieId;
		this.kind = kind;
		this.bytes = bytes;
	}

	byte[] getBytes() {
		return bytes;
	}

}
