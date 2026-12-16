package com.cinema.diary;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import com.cinema.booking.CalendarFile;
import com.cinema.diary.DiaryRepository.CalendarItem;
import com.cinema.diary.DiaryRepository.Kind;
import com.cinema.mail.Formats;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** A private address that calendar apps read again and again. They can't log in, so whoever has the address can read it. */
@RestController
@RequestMapping("/api")
class CalendarSubscriptionController {

	/** path is null without a subscription. */
	record LinkDto(String path) {
	}

	private final SecureRandom random = new SecureRandom();
	private final DiaryRepository diary;

	CalendarSubscriptionController(DiaryRepository diary) {
		this.diary = diary;
	}

	@GetMapping("/me/calendar-link")
	LinkDto link(@AuthenticationPrincipal Jwt jwt) {
		return new LinkDto(diary.findCalendarToken(userId(jwt)).map(CalendarSubscriptionController::path).orElse(null));
	}

	/** Also replaces an existing link, which stops working. */
	@PostMapping("/me/calendar-link")
	LinkDto create(@AuthenticationPrincipal Jwt jwt) {
		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		diary.setCalendarToken(userId(jwt), token);
		return new LinkDto(path(token));
	}

	@DeleteMapping("/me/calendar-link")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void revoke(@AuthenticationPrincipal Jwt jwt) {
		diary.setCalendarToken(userId(jwt), null);
	}

	/** Only what is certain, and nothing that gets someone in or their snacks: no QR code, no pickup code. */
	@GetMapping(path = "/calendar/{token}.ics", produces = CalendarFile.TYPE)
	byte[] feed(@PathVariable String token) {
		var subscriber = diary.findSubscriber(token).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		var formats = Formats.of(subscriber.language());
		Instant now = Instant.now();
		return CalendarFile.feed(diary.findCalendar(subscriber.id(), now.minus(Duration.ofDays(90)), now.plus(Duration.ofDays(365))).stream()
			.filter(plan -> plan.kind() == Kind.BOOKING || plan.kind() == Kind.EVENT || plan.kind() == Kind.HIRE)
			.map(plan -> entry(plan, formats))
			.toList());
	}

	private static CalendarFile.Entry entry(CalendarItem plan, Formats formats) {
		boolean hire = plan.kind() == Kind.HIRE;
		// The same ids as in the files for a single booking, so a calendar that has both shows one
		return new CalendarFile.Entry((hire ? "hire-" : "booking-") + plan.id(), plan.startsAt(), plan.endsAt(),
				hire ? formats.text("calendar.hire") : plan.title(), plan.hallName(),
				formats.text("format.label", formats.text(hire ? "label.guests" : "label.seats"), plan.people()));
	}

	private static String path(String token) {
		return "/api/calendar/" + token + ".ics";
	}

	private static Long userId(Jwt jwt) {
		return Long.valueOf(jwt.getSubject());
	}

}
