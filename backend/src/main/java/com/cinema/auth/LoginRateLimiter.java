package com.cinema.auth;

import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

// shortcut: counts live in this process and use the direct client IP; move to a shared store and
// configure forwarded headers when running several instances or behind a proxy
@Component
class LoginRateLimiter {

	private static final int MAX_ATTEMPTS_PER_MINUTE = 10;

	private final Map<String, Integer> attempts = new HashMap<>();
	private long currentMinute;

	synchronized boolean tryAcquire(String ip) {
		long minute = System.currentTimeMillis() / 60_000;
		if (minute != currentMinute) {
			attempts.clear();
			currentMinute = minute;
		}
		return attempts.merge(ip, 1, Integer::sum) <= MAX_ATTEMPTS_PER_MINUTE;
	}

}
