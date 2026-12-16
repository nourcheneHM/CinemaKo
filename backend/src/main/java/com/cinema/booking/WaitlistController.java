package com.cinema.booking;

import java.time.Instant;
import java.util.List;

import com.cinema.booking.WaitlistRepository.Place;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class WaitlistController {

	private final WaitlistService service;
	private final WaitlistRepository waitlist;

	WaitlistController(WaitlistService service, WaitlistRepository waitlist) {
		this.service = service;
		this.waitlist = waitlist;
	}

	@GetMapping("/api/me/waitlist")
	List<Place> myPlaces(@AuthenticationPrincipal Jwt jwt) {
		return waitlist.findPlaces(Long.valueOf(jwt.getSubject()), Instant.now());
	}

	@PostMapping("/api/showtimes/{showtimeId}/waitlist")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void join(@PathVariable Long showtimeId, @AuthenticationPrincipal Jwt jwt) {
		service.join(showtimeId, Long.valueOf(jwt.getSubject()));
	}

	@DeleteMapping("/api/showtimes/{showtimeId}/waitlist")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void leave(@PathVariable Long showtimeId, @AuthenticationPrincipal Jwt jwt) {
		service.leave(showtimeId, Long.valueOf(jwt.getSubject()));
	}

}
