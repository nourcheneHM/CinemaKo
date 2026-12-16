package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import com.cinema.auth.AuthRateLimiter;
import com.cinema.booking.BookingRepository.BookingRow;
import com.cinema.booking.BookingRepository.SeatRow;
import com.cinema.booking.BookingRepository.SnackRow;
import com.cinema.mail.Formats;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class BookingController {

	record CheckoutDto(String url) {
	}

	record VerifyRequest(@NotBlank @Size(max = 200) String token) {
	}

	/** quantities is keyed by snack id. freeSnackId is paid with loyalty points. */
	record SnackOrder(@NotNull @Size(max = 20) Map<@NotNull Long, @NotNull @Min(1) @Max(10) Integer> quantities,
			Long freeSnackId) {
	}

	/** A promo code or the code of a gift card. */
	record CodeRequest(@NotBlank @Size(max = 30) String code) {
	}

	record PickupRequest(@NotBlank @Size(max = 20) String code) {
	}

	record LoyaltyDto(String memberNumber, long points, int freeSnackPoints) {
	}

	record SnackDto(Long snackId, String name, int quantity, BigDecimal total, int points) {
	}

	record SeatDto(String label, String type, BigDecimal price) {
	}

	/** What came off the price, and what of the total is left for the bank card, after the gift card. */
	record PaymentDto(String promoCode, BigDecimal promoDiscount, BigDecimal giftCard, BigDecimal due) {
	}

	/** seats is empty once a booking is cancelled or refunded, because its seats were freed. */
	record BookingDto(Long id, Long movieId, Long showtimeId, String movieTitle, String hallName, Instant startsAt,
			Instant endsAt, Booking.Status status, BigDecimal total, Instant holdExpiresAt, Instant ticketUsedAt, List<SeatDto> seats,
			List<SnackDto> snacks, boolean checkoutStarted, String pickupCode, Instant snacksCollectedAt,
			PaymentDto payment) {

		static BookingDto of(BookingRow row, List<SeatRow> seats, List<SnackRow> snacks) {
			return new BookingDto(row.id(), row.movieId(), row.showtimeId(), row.movieTitle(), row.hallName(),
					row.startsAt(), row.startsAt().plus(Duration.ofMinutes(row.durationMinutes())), row.status(), row.total(), row.holdExpiresAt(), row.ticketUsedAt(), seats.stream()
						.map(seat -> new SeatDto(seat.rowLabel() + seat.number(), seat.type().name(), seat.price()))
						.toList(),
					snacks.stream()
						.map(snack -> new SnackDto(snack.snackId(), snack.name(), snack.quantity(), snack.total(), snack.points()))
						.toList(),
					row.stripeSessionId() != null, row.pickupCode(), row.snacksCollectedAt(),
					new PaymentDto(row.promoCode(), row.promoDiscount(), row.giftCardAmount(), row.total().subtract(row.giftCardAmount())));
		}

	}

	private final BookingRepository bookings;
	private final PaymentService payments;
	private final SnackOrderService snackOrders;
	private final DiscountService discounts;
	private final TicketTokens tokens;
	private final ApplicationEventPublisher events;
	private final AuthRateLimiter rateLimiter;

	BookingController(BookingRepository bookings, PaymentService payments, SnackOrderService snackOrders,
			DiscountService discounts, TicketTokens tokens,
			ApplicationEventPublisher events, AuthRateLimiter rateLimiter) {
		this.bookings = bookings;
		this.payments = payments;
		this.snackOrders = snackOrders;
		this.discounts = discounts;
		this.tokens = tokens;
		this.events = events;
		this.rateLimiter = rateLimiter;
	}

	@GetMapping("/me/bookings")
	List<BookingDto> myBookings(@AuthenticationPrincipal Jwt jwt) {
		Long userId = Long.valueOf(jwt.getSubject());
		var seats = bookings.findSeatsByUser(userId).stream().collect(Collectors.groupingBy(SeatRow::bookingId));
		var snacks = bookings.findSnacksByUser(userId).stream().collect(Collectors.groupingBy(SnackRow::bookingId));
		return bookings.findRowsByUser(userId).stream()
			.map(row -> BookingDto.of(row, seats.getOrDefault(row.id(), List.of()),
					snacks.getOrDefault(row.id(), List.of())))
			.toList();
	}

	@GetMapping("/me/loyalty")
	LoyaltyDto loyalty(@AuthenticationPrincipal Jwt jwt) {
		Long userId = Long.valueOf(jwt.getSubject());
		return new LoyaltyDto("%06d".formatted(userId), bookings.countPoints(userId, 0L), SnackOrderService.FREE_SNACK_POINTS);
	}

	@PutMapping("/bookings/{id}/snacks")
	BookingDto orderSnacks(@PathVariable Long id, @Valid @RequestBody SnackOrder order, @AuthenticationPrincipal Jwt jwt) {
		snackOrders.order(id, Long.valueOf(jwt.getSubject()), order.quantities(), order.freeSnackId());
		return find(id);
	}

	@PostMapping("/bookings/{id}/codes")
	BookingDto applyCode(@PathVariable Long id, @Valid @RequestBody CodeRequest request, @AuthenticationPrincipal Jwt jwt) {
		rateLimiter.check("code", jwt.getSubject()); // so nobody can guess codes
		discounts.apply(id, Long.valueOf(jwt.getSubject()), request.code());
		return find(id);
	}

	@DeleteMapping("/bookings/{id}/codes")
	BookingDto removeCodes(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
		discounts.removeAll(id, Long.valueOf(jwt.getSubject()));
		return find(id);
	}

	private BookingDto find(Long id) {
		return BookingDto.of(bookings.findRow(id), bookings.findSeats(id), bookings.findSnacks(id));
	}

	@PostMapping("/bookings/{id}/checkout")
	CheckoutDto checkout(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
		rateLimiter.check("checkout", jwt.getSubject()); // each one calls Stripe
		return new CheckoutDto(payments.startCheckout(id, Long.valueOf(jwt.getSubject())));
	}

	@GetMapping(path = "/bookings/{id}/ticket", produces = MediaType.IMAGE_PNG_VALUE)
	byte[] ticket(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
		requireOwnPaid(id, jwt);
		return tokens.qrPng(id);
	}

	@GetMapping(path = "/bookings/{id}/calendar", produces = CalendarFile.TYPE)
	byte[] calendar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
		requireOwnPaid(id, jwt);
		return CalendarFile.of(bookings.findRow(id), bookings.findSeats(id));
	}

	private void requireOwnPaid(Long id, Jwt jwt) {
		var booking = bookings.findById(id)
			.filter(found -> found.getUserId().equals(Long.valueOf(jwt.getSubject())))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (booking.getStatus() != Booking.Status.PAID) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking isn't paid");
		}
	}

	@PostMapping("/admin/tickets/verify")
	@Transactional
	BookingDto verifyTicket(@Valid @RequestBody VerifyRequest request, Locale locale) {
		Long id = tokens.verify(request.token())
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "This is not a valid ticket"));
		boolean accepted = bookings.useTicket(id, Instant.now()) == 1;
		BookingRow booking = bookings.findRow(id);
		if (!accepted) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, booking != null && booking.ticketUsedAt() != null
					? usedOn(locale, "ticket.used", booking.ticketUsedAt()) : "This booking isn't paid");
		}
		events.publishEvent(new BookingEvent(id, BookingEvent.Type.TICKET_USED));
		return find(id);
	}

	/** The snack bar types the code from the ticket and hands over what is on the list, once. */
	@PostMapping("/admin/snacks/pickup")
	@Transactional
	BookingDto collectSnacks(@Valid @RequestBody PickupRequest request, Locale locale) {
		Long id = bookings.findIdByPickupCode(request.code().strip().toUpperCase(Locale.ROOT))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No order has this code"));
		if (bookings.collectSnacks(id, Instant.now()) == 0) {
			var collectedAt = bookings.findRow(id).snacksCollectedAt();
			throw new ResponseStatusException(HttpStatus.CONFLICT, collectedAt == null ? "This booking isn't paid"
					: usedOn(locale, "pickup.used", collectedAt));
		}
		return find(id);
	}

	private static String usedOn(Locale locale, String text, Instant when) {
		var formats = Formats.of(locale);
		return formats.text(text, formats.dayAndTime(when));
	}

}
