package com.cinema.auth;

import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

// shortcut: counts live in this process and use the direct client IP; move to a shared store and
// configure forwarded headers when running several instances or behind a proxy
/** Logins and registrations each have their own count per IP. */
@Component
class AuthRateLimiter {

	private static final int MAX_ATTEMPTS_PER_MINUTE = 10;

	private final Map<String, Integer> attempts = new HashMap<>();
	private long currentMinute;

	synchronized boolean tryAcquire(String action, String ip) {
		long minute = System.currentTimeMillis() / 60_000;
		if (minute != currentMinute) {
			attempts.clear();
			currentMinute = minute;
		}
		return attempts.merge(action + ' ' + ip, 1, Integer::sum) <= MAX_ATTEMPTS_PER_MINUTE;
	}

}
