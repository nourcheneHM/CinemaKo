package com.cinema.review;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "reviews")
class Review {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long movieId;

	private Long userId;

	private int stars;

	private String text;

	private boolean hidden;

	private Instant createdAt;

	protected Review() {
	}

	Review(Long movieId, Long userId, int stars, String text) {
		this.movieId = movieId;
		this.userId = userId;
		this.stars = stars;
		this.text = text;
		this.createdAt = Instant.now();
	}

	void setHidden(boolean hidden) {
		this.hidden = hidden;
	}

}
