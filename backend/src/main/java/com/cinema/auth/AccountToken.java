package com.cinema.auth;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A one-time link sent by email. */
@Entity
@Table(name = "account_tokens")
class AccountToken {

	enum Purpose { RESET_PASSWORD, CHANGE_EMAIL, VERIFY_EMAIL }

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long userId;

	@Enumerated(EnumType.STRING)
	private Purpose purpose;

	private String tokenHash;

	private String newEmail;

	private Instant expiresAt;

	protected AccountToken() {
	}

	AccountToken(Long userId, Purpose purpose, String tokenHash, String newEmail, Instant expiresAt) {
		this.userId = userId;
		this.purpose = purpose;
		this.tokenHash = tokenHash;
		this.newEmail = newEmail;
		this.expiresAt = expiresAt;
	}

	Long getUserId() {
		return userId;
	}

	String getNewEmail() {
		return newEmail;
	}

	Instant getExpiresAt() {
		return expiresAt;
	}

}
