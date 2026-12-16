package com.cinema.hallrequest;

import java.time.Instant;
import java.util.List;

import com.cinema.auth.AccountDeleted;
import com.cinema.auth.AuthRateLimiter;
import com.cinema.auth.UserRepository;
import com.cinema.booking.CalendarFile;
import com.cinema.catalog.HallRepository;
import com.cinema.catalog.ShowtimeRepository;
import com.cinema.hallrequest.HallRequestEmails.HallRequestEvent;
import com.cinema.hallrequest.HallRequestEmails.Step;
import com.cinema.hallrequest.HallRequestRepository.HallRequestDto;
import com.cinema.mail.Formats;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
@Transactional
class HallRequestController {

	record CreateRequest(@NotNull Long hallId, @NotNull @Future Instant startsAt, @NotNull Instant endsAt,
			@Min(1) @Max(1000) int guestCount, @Size(max = 2000) String message) {
	}

	/** Goes into the email to the customer. The whole body may be left out. */
	record NoteRequest(@Size(max = 1000) String note) {
	}

	record CreatedDto(Long id, HallRequest.Status status) {
	}

	private final HallRequestRepository requests;
	private final HallRepository halls;
	private final ShowtimeRepository showtimes;
	private final ApplicationEventPublisher events;
	private final AuthRateLimiter rateLimiter;
	private final UserRepository users;

	HallRequestController(HallRequestRepository requests, HallRepository halls, ShowtimeRepository showtimes,
			ApplicationEventPublisher events, AuthRateLimiter rateLimiter, UserRepository users) {
		this.requests = requests;
		this.halls = halls;
		this.showtimes = showtimes;
		this.events = events;
		this.rateLimiter = rateLimiter;
		this.users = users;
	}

	@PostMapping("/hall-requests")
	@ResponseStatus(HttpStatus.CREATED)
	CreatedDto create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt jwt) {
		rateLimiter.check("hall-request", jwt.getSubject()); // each one sends an email
		users.requireVerifiedEmail(Long.valueOf(jwt.getSubject()));
		if (!request.endsAt().isAfter(request.startsAt())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The end must be after the start");
		}
		if (!halls.existsById(request.hallId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown hall");
		}
		var saved = requests.save(new HallRequest(Long.valueOf(jwt.getSubject()), request.hallId(), request.startsAt(),
				request.endsAt(), request.guestCount(), request.message()));
		events.publishEvent(new HallRequestEvent(saved.getId(), Step.RECEIVED));
		return new CreatedDto(saved.getId(), HallRequest.Status.PENDING);
	}

	@GetMapping("/me/hall-requests")
	List<HallRequestDto> myRequests(@AuthenticationPrincipal Jwt jwt) {
		return requests.findDtosByUser(Long.valueOf(jwt.getSubject()));
	}

	@PostMapping("/hall-requests/{id}/cancel")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void cancelOwn(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
		Long userId = Long.valueOf(jwt.getSubject());
		if (requests.cancelOwn(id, userId, Instant.now()) == 0) {
			throw requests.existsByIdAndUserId(id, userId)
					? new ResponseStatusException(HttpStatus.CONFLICT, "This request can't be cancelled any more")
					: new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		events.publishEvent(new HallRequestEvent(id, Step.CANCELLED_BY_CUSTOMER));
	}

	@GetMapping(path = "/hall-requests/{id}/calendar", produces = CalendarFile.TYPE)
	byte[] calendar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
		if (!requests.existsByIdAndUserId(id, Long.valueOf(jwt.getSubject()))) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		var request = requests.findDto(id);
		if (request.status() != HallRequest.Status.APPROVED) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This hire isn't approved");
		}
		var formats = Formats.of(request.language());
		return CalendarFile.of(new CalendarFile.Entry("hire-" + id, request.startsAt(), request.endsAt(), formats.text("calendar.hire"), request.hallName(),
				formats.text("calendar.hireText", request.guestCount(), id)));
	}

	@GetMapping("/admin/hall-requests")
	List<HallRequestDto> list() {
		return requests.findAllDtos();
	}

	@PostMapping("/admin/hall-requests/{id}/approve")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void approve(@PathVariable Long id, @Valid @RequestBody(required = false) NoteRequest note) {
		showtimes.lockSchedule();
		decide(id, HallRequest.Status.APPROVED, note, Step.APPROVED);
		if (requests.hasOverlap(id)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The hall is already in use at that time");
		}
	}

	@PostMapping("/admin/hall-requests/{id}/reject")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void reject(@PathVariable Long id, @Valid @RequestBody(required = false) NoteRequest note) {
		decide(id, HallRequest.Status.REJECTED, note, Step.REJECTED);
	}

	/** The hall is free again at once, because only approved requests block it. */
	@PostMapping("/admin/hall-requests/{id}/cancel")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void cancelApproved(@PathVariable Long id, @Valid @RequestBody(required = false) NoteRequest note) {
		if (requests.cancelApproved(id, text(note), Instant.now()) == 0) {
			throw requests.existsById(id)
					? new ResponseStatusException(HttpStatus.CONFLICT, "Only an approved hire that hasn't started can be cancelled")
					: new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		events.publishEvent(new HallRequestEvent(id, Step.CANCELLED_BY_CINEMA));
	}

	/** An approved request stays, because it keeps the hall reserved, but without the messages. */
	@EventListener
	void accountDeleted(AccountDeleted event) {
		requests.deleteUnapproved(event.userId());
		requests.clearMessages(event.userId());
	}

	private static String text(NoteRequest note) {
		return note == null || note.note() == null || note.note().isBlank() ? null : note.note().strip();
	}

	private void decide(Long id, HallRequest.Status status, NoteRequest note, Step step) {
		if (requests.decide(id, status, text(note)) == 0) {
			throw requests.existsById(id)
					? new ResponseStatusException(HttpStatus.CONFLICT, "This request was already decided")
					: new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		events.publishEvent(new HallRequestEvent(id, step));
	}

}
