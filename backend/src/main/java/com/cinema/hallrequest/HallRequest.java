package com.cinema.hallrequest;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "hall_requests")
class HallRequest {

	enum Status { PENDING, APPROVED, REJECTED, CANCELLED }

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long userId;

	private Long hallId;

	private Instant startsAt;

	private Instant endsAt;

	private int guestCount;

	private String message;

	@Enumerated(EnumType.STRING)
	private Status status = Status.PENDING;

	private String adminNote;

	protected HallRequest() {
	}

	HallRequest(Long userId, Long hallId, Instant startsAt, Instant endsAt, int guestCount, String message) {
		this.userId = userId;
		this.hallId = hallId;
		this.startsAt = startsAt;
		this.endsAt = endsAt;
		this.guestCount = guestCount;
		this.message = message;
	}

	Long getId() {
		return id;
	}

}
