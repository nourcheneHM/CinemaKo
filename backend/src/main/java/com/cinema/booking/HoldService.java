package com.cinema.booking;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import com.cinema.auth.AccountDeleted;
import com.cinema.auth.UserRepository;
import com.cinema.booking.Booking.BookedSeat;
import com.cinema.catalog.SeatRepository;
import com.cinema.catalog.ShowtimeRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
class HoldService {

	private static final Duration HOLD = Duration.ofMinutes(10);

	private static final int MAX_SEATS_PER_USER = 10;

	private final BookingRepository bookings;
	private final ShowtimeRepository showtimes;
	private final SeatRepository seats;
	private final UserRepository users;
	private final ApplicationEventPublisher events;

	HoldService(BookingRepository bookings, ShowtimeRepository showtimes, SeatRepository seats,
			UserRepository users, ApplicationEventPublisher events) {
		this.bookings = bookings;
		this.showtimes = showtimes;
		this.seats = seats;
		this.users = users;
		this.events = events;
	}

	Booking hold(Long showtimeId, Set<Long> seatIds, Long userId) {
		users.requireVerifiedEmail(userId);
		Instant now = Instant.now();
		var showtime = showtimes.findLockedById(showtimeId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (!showtime.getStartsAt().isAfter(now)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This showtime has already started");
		}
		// Sorted by id, so two requests for the same seats can't deadlock
		var chosen = seats.findByHallIdAndIdInOrderById(showtime.getHallId(), seatIds);
		if (chosen.size() != seatIds.size()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown seat for this showtime");
		}
		if (chosen.stream().anyMatch(seat -> seat.getPairId() != null && !seatIds.contains(seat.getPairId()))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Couple seats must be booked in pairs");
		}
		// Locked, so parallel requests by one user can't each pass the seat limit
		users.findLockedById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		releaseExpired(now);
		if (bookings.countSeats(userId, showtimeId) + chosen.size() > MAX_SEATS_PER_USER) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"You can book at most " + MAX_SEATS_PER_USER + " seats for one showtime");
		}
		var booked = chosen.stream()
			.map(seat -> new BookedSeat(showtimeId, seat.getId(), seat.getType().price(showtime.getBasePrice())))
			.toList();
		try {
			// The unique constraint on (showtime_id, seat_id) decides who wins
			var booking = bookings.saveAndFlush(new Booking(userId, showtimeId, now.plus(HOLD), booked));
			events.publishEvent(new BookingEvent(booking.getId(), BookingEvent.Type.HELD));
			events.publishEvent(new SeatsChanged(showtimeId));
			return booking;
		}
		catch (DataIntegrityViolationException e) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "One of these seats was just taken");
		}
	}

	void release(Long bookingId, Long showtimeId, Long userId) {
		if (bookings.cancelHold(bookingId, showtimeId, userId) == 0) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		bookings.freeSeats(bookingId);
		events.publishEvent(new SeatsChanged(showtimeId));
	}

	/** Seats they hadn't paid for are free again. If a payment is still under way, the webhook refunds it. */
	@EventListener
	void accountDeleted(AccountDeleted event) {
		for (var booking : bookings.findLockedHolds(event.userId())) {
			booking.setStatus(Booking.Status.CANCELLED);
			bookings.freeSeats(booking.getId());
			events.publishEvent(new SeatsChanged(booking.getShowtimeId()));
		}
		bookings.deleteNeverPaid(event.userId());
	}

	@Scheduled(fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
	void releaseExpired() {
		releaseExpired(Instant.now());
	}

	private void releaseExpired(Instant now) {
		var expired = bookings.releaseExpired(now);
		expired.forEach(id -> events.publishEvent(new BookingEvent(id, BookingEvent.Type.EXPIRED)));
		bookings.findShowtimeIds(expired).forEach(id -> events.publishEvent(new SeatsChanged(id)));
	}

}
