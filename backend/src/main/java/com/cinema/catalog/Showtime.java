package com.cinema.catalog;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "showtimes")
public class Showtime {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long movieId;

	private Long hallId;

	private Instant startsAt;

	private BigDecimal basePrice;

	public Long getId() {
		return id;
	}

	Long getMovieId() {
		return movieId;
	}

	public Long getHallId() {
		return hallId;
	}

	public Instant getStartsAt() {
		return startsAt;
	}

	public BigDecimal getBasePrice() {
		return basePrice;
	}

	void update(ShowtimeRequest request) {
		movieId = request.movieId();
		hallId = request.hallId();
		startsAt = request.startsAt();
		basePrice = request.basePrice();
	}

}
