package com.cinema.auth;

import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

// shortcut: counts live in this process and use the direct client IP; move to a shared store and
// configure forwarded headers when running several instances or behind a proxy
/** Counts each action separately. The key is an IP address, or a user id where that user's password is checked. */
@Component
class AuthRateLimiter {

	private static final int MAX_ATTEMPTS_PER_MINUTE = 10;

	private final Map<String, Integer> attempts = new HashMap<>();
	private long currentMinute;

	synchronized boolean tryAcquire(String action, String key) {
		long minute = System.currentTimeMillis() / 60_000;
		if (minute != currentMinute) {
			attempts.clear();
			currentMinute = minute;
		}
		return attempts.merge(action + ' ' + key, 1, Integer::sum) <= MAX_ATTEMPTS_PER_MINUTE;
	}

	static ResponseStatusException tooManyAttempts() {
		return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts, try again in a minute");
	}

}
