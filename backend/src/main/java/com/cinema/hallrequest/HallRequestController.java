package com.cinema.hallrequest;

import java.time.Instant;
import java.util.List;

import com.cinema.auth.AccountDeleted;
import com.cinema.catalog.HallRepository;
import com.cinema.catalog.ShowtimeRepository;
import com.cinema.hallrequest.HallRequestEmails.HallRequestEvent;
import com.cinema.hallrequest.HallRequestRepository.HallRequestDto;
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

	record CreatedDto(Long id, HallRequest.Status status) {
	}

	private final HallRequestRepository requests;
	private final HallRepository halls;
	private final ShowtimeRepository showtimes;
	private final ApplicationEventPublisher events;

	HallRequestController(HallRequestRepository requests, HallRepository halls, ShowtimeRepository showtimes,
			ApplicationEventPublisher events) {
		this.requests = requests;
		this.halls = halls;
		this.showtimes = showtimes;
		this.events = events;
	}

	@PostMapping("/hall-requests")
	@ResponseStatus(HttpStatus.CREATED)
	CreatedDto create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt jwt) {
		if (!request.endsAt().isAfter(request.startsAt())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The end must be after the start");
		}
		if (!halls.existsById(request.hallId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown hall");
		}
		var saved = requests.save(new HallRequest(Long.valueOf(jwt.getSubject()), request.hallId(), request.startsAt(),
				request.endsAt(), request.guestCount(), request.message()));
		events.publishEvent(new HallRequestEvent(saved.getId(), HallRequest.Status.PENDING));
		return new CreatedDto(saved.getId(), HallRequest.Status.PENDING);
	}

	@GetMapping("/admin/hall-requests")
	List<HallRequestDto> list() {
		return requests.findAllDtos();
	}

	@PostMapping("/admin/hall-requests/{id}/approve")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void approve(@PathVariable Long id) {
		showtimes.lockSchedule();
		decide(id, HallRequest.Status.APPROVED);
		if (requests.hasOverlap(id)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The hall is already in use at that time");
		}
	}

	@PostMapping("/admin/hall-requests/{id}/reject")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void reject(@PathVariable Long id) {
		decide(id, HallRequest.Status.REJECTED);
	}

	/** An approved request stays, because it keeps the hall reserved, but without the message. */
	@EventListener
	void accountDeleted(AccountDeleted event) {
		requests.deleteUnapproved(event.userId());
		requests.clearMessages(event.userId());
	}

	private void decide(Long id, HallRequest.Status status) {
		if (requests.decide(id, status) == 0) {
			throw requests.existsById(id)
					? new ResponseStatusException(HttpStatus.CONFLICT, "This request was already decided")
					: new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		events.publishEvent(new HallRequestEvent(id, status));
	}

}
