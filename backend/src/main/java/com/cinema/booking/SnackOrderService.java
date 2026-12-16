package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Map;

import com.cinema.auth.UserRepository;
import com.cinema.booking.Booking.BookedSnack;
import com.cinema.catalog.Snack;
import com.cinema.catalog.SnackRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
class SnackOrderService {

	/** What a free snack costs in loyalty points. */
	static final int FREE_SNACK_POINTS = 100;

	private final BookingRepository bookings;
	private final SnackRepository snacks;
	private final UserRepository users;

	SnackOrderService(BookingRepository bookings, SnackRepository snacks, UserRepository users) {
		this.bookings = bookings;
		this.snacks = snacks;
		this.users = users;
	}

	/** Replaces the whole order of a held booking. freeSnackId is paid with points and may be null. */
	void order(Long bookingId, Long userId, Map<Long, Integer> quantities, Long freeSnackId) {
		// Locked, so two bookings can't spend the same points
		users.findLockedById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		var booking = bookings.findLockedById(bookingId)
			.filter(found -> found.getUserId().equals(userId))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (booking.getStatus() != Booking.Status.HELD || !booking.getHoldExpiresAt().isAfter(Instant.now())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This hold has expired or is already paid");
		}
		// Stripe's page shows the old total
		if (booking.getStripeSessionId() != null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "You already started paying, so the snacks can't change any more");
		}
		var order = new ArrayList<BookedSnack>();
		quantities.forEach((id, quantity) -> {
			var snack = findAvailable(id);
			order.add(new BookedSnack(id, snack.getName(), snack.getPrice(), quantity, 0));
		});
		if (freeSnackId != null) {
			var snack = findAvailable(freeSnackId);
			if (snack.getKind() != Snack.Kind.SNACK) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Points can't pay for a combo");
			}
			if (bookings.countPoints(userId, bookingId) < FREE_SNACK_POINTS) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "A free snack takes " + FREE_SNACK_POINTS + " points");
			}
			order.add(new BookedSnack(freeSnackId, snack.getName(), BigDecimal.ZERO, 1, FREE_SNACK_POINTS));
		}
		booking.order(order);
	}

	private Snack findAvailable(Long id) {
		return snacks.findById(id).filter(Snack::isAvailable)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "One of these snacks isn't sold any more"));
	}

}
