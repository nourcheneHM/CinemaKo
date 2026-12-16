package com.cinema.booking;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "waitlist")
class WaitlistEntry {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long showtimeId;

	private Long userId;

	/** Null while waiting. Afterwards they can join again, at the end. */
	private Instant notifiedAt;

	protected WaitlistEntry() {
	}

	WaitlistEntry(Long showtimeId, Long userId) {
		this.showtimeId = showtimeId;
		this.userId = userId;
	}

	Instant getNotifiedAt() {
		return notifiedAt;
	}

}
