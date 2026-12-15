package com.cinema.auth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** What a new password must be, wherever one is chosen. */
@Component
class PasswordRules {

	private static final int MIN_LENGTH = 10;
	// BCrypt reads no further than this
	private static final int MAX_BYTES = 72;

	/** Those of at least 10 characters among the 100,000 most used passwords (SecLists, MIT licence), in lower case. */
	private final Set<String> common;

	PasswordRules() throws IOException {
		common = new ClassPathResource("common-passwords.txt").getContentAsString(StandardCharsets.UTF_8).lines()
			.collect(Collectors.toUnmodifiableSet());
	}

	void check(String password) {
		if (password.length() < MIN_LENGTH) {
			throw reject("Use at least " + MIN_LENGTH + " characters for your password");
		}
		if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
			throw reject("Password is too long");
		}
		if (common.contains(password.toLowerCase(Locale.ROOT)) || password.chars().distinct().count() < 5) {
			throw reject("This password is too easy to guess, choose another one");
		}
	}

	private static ResponseStatusException reject(String message) {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
	}

}
