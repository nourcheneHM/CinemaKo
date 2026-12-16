package com.cinema.hallrequest;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import com.cinema.hallrequest.HallRequestRepository.HallRequestDto;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** What occupies the halls. */
@RestController
class ScheduleController {

	private static final Instant FOREVER = Instant.parse("9999-01-01T00:00:00Z");

	/** No film or event lasts longer, see MovieRequest and EventRequest. */
	private static final Duration LONGEST = Duration.ofMinutes(600);

	enum Kind { SHOWTIME, EVENT, PRIVATE }

	/** id is the showtime's, or the request's for PRIVATE. request is null for the others, and they have no title. */
	record Block(Kind kind, Long id, Long hallId, String hallName, String title, Instant startsAt, Instant endsAt,
			Long soldSeats, Long capacity, HallRequestDto request) {
	}

	/** Public, so nothing about the customer. */
	record PrivateScreening(String hallName, Instant startsAt, Instant endsAt) {
	}

	private final HallRequestRepository requests;

	ScheduleController(HallRequestRepository requests) {
		this.requests = requests;
	}

	/** Everything that takes place, even partly, between the two times. */
	@GetMapping("/api/admin/schedule")
	List<Block> schedule(@RequestParam Instant from, @RequestParam Instant to) {
		if (!to.isAfter(from)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The end must be after the start");
		}
		var showings = requests.findShowings(from.minus(LONGEST), to).stream()
			.map(s -> new Block(s.isEvent() ? Kind.EVENT : Kind.SHOWTIME, s.showtimeId(), s.hallId(), s.hallName(), s.title(),
					s.startsAt(), s.startsAt().plus(Duration.ofMinutes(s.durationMinutes())), s.soldSeats(), s.capacity(), null))
			.filter(block -> block.endsAt().isAfter(from));
		var hires = requests.findApproved(from, to).stream()
			.map(r -> new Block(Kind.PRIVATE, r.id(), r.hallId(), r.hallName(), null, r.startsAt(), r.endsAt(), null, null, r));
		return Stream.concat(showings, hires).sorted(Comparator.comparing(Block::startsAt)).toList();
	}

	@GetMapping("/api/showtimes/private")
	List<PrivateScreening> privateScreenings() {
		return requests.findApproved(Instant.now(), FOREVER).stream()
			.map(r -> new PrivateScreening(r.hallName(), r.startsAt(), r.endsAt()))
			.toList();
	}

}
