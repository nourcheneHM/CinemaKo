package com.cinema.booking;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.stream.Collectors;

import com.cinema.booking.Booking.Status;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
class PaymentService {

	private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

	// Stripe refuses less than 30 minutes, counted when the request reaches it, hence the extra seconds.
	// The hold must outlast the session.
	private static final Duration SESSION = Duration.ofMinutes(30).plusSeconds(30);
	private static final Duration CHECKOUT_HOLD = Duration.ofMinutes(31);

	// Read aloud and typed, so without letters and digits that look alike
	private static final String CODE_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
	private static final SecureRandom RANDOM = new SecureRandom();

	private final BookingRepository bookings;
	private final StripeGateway stripe;
	private final ApplicationEventPublisher events;

	PaymentService(BookingRepository bookings, StripeGateway stripe, ApplicationEventPublisher events) {
		this.bookings = bookings;
		this.stripe = stripe;
		this.events = events;
	}

	/** Returns the URL of the payment page, or of the ticket if promo codes and gift cards already cover everything. */
	// shortcut: the booking row and a database connection stay locked during the Stripe call;
	// split it into two transactions if many people check out at once
	String startCheckout(Long bookingId, Long userId) {
		var booking = bookings.findLockedById(bookingId)
			.filter(found -> found.getUserId().equals(userId))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		Instant now = Instant.now();
		if (booking.getStatus() != Status.HELD || !booking.getHoldExpiresAt().isAfter(now)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This hold has expired or is already paid");
		}
		// One session per booking, so it can't be paid twice
		if (booking.getStripeSessionId() != null) {
			String url = stripe.findOpenUrl(bookingId, booking.getStripeSessionId());
			if (url == null) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "This payment is already finished");
			}
			return url;
		}
		if (booking.getDue().signum() == 0) {
			confirm(booking);
			return "/bookings/" + bookingId + "/success";
		}
		var session = stripe.createSession(bookingId, bookings.findRow(bookingId).movieTitle(),
				bookings.findSeats(bookingId), bookings.findSnacks(bookingId),
				booking.getDiscount(), now.plus(SESSION));
		booking.startCheckout(session.id(), now.plus(CHECKOUT_HOLD));
		return session.url();
	}

	/** Safe to call again for the same session: the row lock and the status decide. */
	void paymentCompleted(Long bookingId, String sessionId, String paymentIntentId) {
		var booking = bookings.findLockedById(bookingId).orElse(null);
		if (booking == null || !sessionId.equals(booking.getStripeSessionId())) {
			log.warn("Ignoring payment for session {}: it doesn't belong to booking {}", sessionId, bookingId);
			return;
		}
		switch (booking.getStatus()) {
			case HELD -> confirm(booking);
			case CANCELLED -> {
				// The hold ended and its seats were freed. If the refund fails, Stripe sends the event again.
				stripe.refund(bookingId, paymentIntentId);
				booking.setStatus(Status.REFUNDED);
				publish(bookingId, BookingEvent.Type.REFUNDED);
			}
			case PAID, REFUNDED -> log.info("Booking {} was already handled", bookingId);
		}
	}

	private void confirm(Booking booking) {
		bookings.lockInvoiceNumbers();
		// If the pickup code ever already exists, the webhook fails and Stripe's retry gets another one
		booking.pay(bookings.nextInvoiceNumber(), Instant.now(), randomCode(6));
		publish(booking.getId(), BookingEvent.Type.PAID);
		events.publishEvent(new SeatsChanged(booking.getShowtimeId()));
	}

	static String randomCode(int length) {
		return RANDOM.ints(length, 0, CODE_LETTERS.length()).mapToObj(i -> CODE_LETTERS.substring(i, i + 1))
			.collect(Collectors.joining());
	}

	/** A declined card. The customer can try again on the same page, so only the first one is reported to them. */
	void paymentFailed(Long bookingId) {
		bookings.findLockedById(bookingId)
			.filter(booking -> booking.getStatus() == Status.HELD && booking.getPaymentFailedAt() == null)
			.ifPresent(booking -> {
				booking.setPaymentFailedAt(Instant.now());
				publish(bookingId, BookingEvent.Type.PAYMENT_FAILED);
			});
	}

	void sessionExpired(Long bookingId, String sessionId) {
		bookings.findLockedById(bookingId)
			.filter(booking -> booking.getStatus() == Status.HELD && sessionId.equals(booking.getStripeSessionId()))
			.ifPresent(booking -> {
				booking.setStatus(Status.CANCELLED);
				bookings.freeSeats(bookingId);
				publish(bookingId, BookingEvent.Type.EXPIRED);
				events.publishEvent(new SeatsChanged(booking.getShowtimeId()));
			});
	}

	private void publish(Long bookingId, BookingEvent.Type type) {
		events.publishEvent(new BookingEvent(bookingId, type));
	}

}
