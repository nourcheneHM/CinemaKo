package com.cinema.diary;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.cinema.auth.AccountDeleted;
import com.cinema.diary.DiaryRepository.CalendarItem;
import com.cinema.diary.DiaryRepository.SeenFilm;
import com.cinema.diary.DiaryRepository.Suggestion;
import com.cinema.mail.Formats;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Someone's own calendar, watchlist and film diary. The user always comes from the token, never from the request. */
@RestController
@RequestMapping("/api/me")
class DiaryController {

	record RatingRequest(@NotNull @Min(1) @Max(5) Integer stars) {
	}

	private final DiaryRepository diary;

	DiaryController(DiaryRepository diary) {
		this.diary = diary;
	}

	@GetMapping("/calendar")
	List<CalendarItem> calendar(@RequestParam Instant from, @RequestParam Instant to, @AuthenticationPrincipal Jwt jwt) {
		if (!to.isAfter(from)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The end must be after the start");
		}
		return diary.findCalendar(userId(jwt), from, to);
	}

	/** Up to three showings on evenings without plans, of the genres they watch most. Empty before the first film. */
	@GetMapping("/suggestions")
	List<Suggestion> suggestions(@AuthenticationPrincipal Jwt jwt) {
		var best = diary.findFreeEvenings(userId(jwt));
		var chosen = new ArrayList<Suggestion>();
		// Best first, so the first showing of an evening is the one to keep. Different films if possible, otherwise one of them again.
		for (boolean sameFilmAgain : new boolean[] { false, true }) {
			for (var showing : best) {
				if (chosen.size() < 3 && chosen.stream().noneMatch(other -> day(other).equals(day(showing))
						|| !sameFilmAgain && other.movieId().equals(showing.movieId()))) {
					chosen.add(showing);
				}
			}
		}
		chosen.sort(Comparator.comparing(Suggestion::startsAt));
		return chosen;
	}

	private static LocalDate day(Suggestion showing) {
		return LocalDate.ofInstant(showing.startsAt(), Formats.ZONE);
	}

	@GetMapping("/diary")
	List<SeenFilm> seen(@AuthenticationPrincipal Jwt jwt) {
		return diary.findSeen(userId(jwt));
	}

	/** Private, and can be changed at any time, unlike a review. */
	@PutMapping("/diary/{movieId}/rating")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void rate(@PathVariable Long movieId, @Valid @RequestBody RatingRequest request, @AuthenticationPrincipal Jwt jwt) {
		if (diary.rate(userId(jwt), movieId, request.stars()) == 0) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can rate a film after you have seen it with a paid ticket");
		}
	}

	@GetMapping("/watchlist")
	List<Long> watchlist(@AuthenticationPrincipal Jwt jwt) {
		return diary.findWatchlist(userId(jwt));
	}

	@PutMapping("/watchlist/{movieId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void watch(@PathVariable Long movieId, @AuthenticationPrincipal Jwt jwt) {
		if (diary.watch(userId(jwt), movieId) == 0) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
	}

	@DeleteMapping("/watchlist/{movieId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void unwatch(@PathVariable Long movieId, @AuthenticationPrincipal Jwt jwt) {
		diary.unwatch(userId(jwt), movieId);
	}

	@EventListener
	void accountDeleted(AccountDeleted event) {
		diary.deleteByUser(event.userId());
	}

	private static Long userId(Jwt jwt) {
		return Long.valueOf(jwt.getSubject());
	}

}
