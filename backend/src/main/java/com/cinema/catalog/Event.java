package com.cinema.catalog;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "events")
class Event {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String title;

	private String description;

	private String imageUrl;

	private Long hallId;

	private Instant startsAt;

	Long getId() {
		return id;
	}

	void update(EventRequest request) {
		title = request.title();
		description = request.description();
		imageUrl = request.imageUrl();
		hallId = request.hallId();
		startsAt = request.startsAt();
	}

}
