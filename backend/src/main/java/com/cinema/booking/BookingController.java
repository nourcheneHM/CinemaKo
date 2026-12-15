package com.cinema.booking;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import javax.imageio.ImageIO;

import com.cinema.booking.BookingRepository.BookingRow;
import com.cinema.booking.BookingRepository.SeatRow;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class BookingController {

	private static final int QR_PIXELS = 300;
	private static final DateTimeFormatter USED_AT = DateTimeFormatter.ofPattern("d MMMM 'at' HH:mm", Locale.ENGLISH)
		.withZone(ZoneId.systemDefault());

	record CheckoutDto(String url) {
	}

	record VerifyRequest(@NotBlank @Size(max = 200) String token) {
	}

	record SeatDto(String label, String type, BigDecimal price) {
	}

	/** seats is empty once a booking is cancelled or refunded, because its seats were freed. */
	record BookingDto(Long id, Long movieId, Long showtimeId, String movieTitle, String hallName, Instant startsAt,
			Booking.Status status, BigDecimal total, Instant holdExpiresAt, Instant ticketUsedAt, List<SeatDto> seats) {

		static BookingDto of(BookingRow row, List<SeatRow> seats) {
			return new BookingDto(row.id(), row.movieId(), row.showtimeId(), row.movieTitle(), row.hallName(),
					row.startsAt(), row.status(), row.total(), row.holdExpiresAt(), row.ticketUsedAt(), seats.stream()
						.map(seat -> new SeatDto(seat.rowLabel() + seat.number(), seat.type().name(), seat.price()))
						.toList());
		}

	}

	private final BookingRepository bookings;
	private final PaymentService payments;
	private final TicketTokens tokens;

	BookingController(BookingRepository bookings, PaymentService payments, TicketTokens tokens) {
		this.bookings = bookings;
		this.payments = payments;
		this.tokens = tokens;
	}

	@GetMapping("/me/bookings")
	List<BookingDto> myBookings(@AuthenticationPrincipal Jwt jwt) {
		Long userId = Long.valueOf(jwt.getSubject());
		var seats = bookings.findSeatsByUser(userId).stream().collect(Collectors.groupingBy(SeatRow::bookingId));
		return bookings.findRowsByUser(userId).stream()
			.map(row -> BookingDto.of(row, seats.getOrDefault(row.id(), List.of())))
			.toList();
	}

	@PostMapping("/bookings/{id}/checkout")
	CheckoutDto checkout(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
		return new CheckoutDto(payments.startCheckout(id, Long.valueOf(jwt.getSubject())));
	}

	@GetMapping(path = "/bookings/{id}/ticket", produces = MediaType.IMAGE_PNG_VALUE)
	byte[] ticket(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) throws IOException, WriterException {
		var booking = bookings.findById(id)
			.filter(found -> found.getUserId().equals(Long.valueOf(jwt.getSubject())))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (booking.getStatus() != Booking.Status.PAID) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking isn't paid");
		}
		return qrPng(tokens.create(id));
	}

	@PostMapping("/admin/tickets/verify")
	@Transactional
	BookingDto verifyTicket(@Valid @RequestBody VerifyRequest request) {
		Long id = tokens.verify(request.token())
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "This is not a valid ticket"));
		boolean accepted = bookings.useTicket(id, Instant.now()) == 1;
		BookingRow booking = bookings.findRow(id);
		if (!accepted) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, booking != null && booking.ticketUsedAt() != null
					? "This ticket was already used on " + USED_AT.format(booking.ticketUsedAt()) : "This booking isn't paid");
		}
		return BookingDto.of(booking, bookings.findSeats(id));
	}

	private static byte[] qrPng(String text) throws IOException, WriterException {
		var matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, QR_PIXELS, QR_PIXELS);
		var image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
		for (int x = 0; x < matrix.getWidth(); x++) {
			for (int y = 0; y < matrix.getHeight(); y++) {
				image.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xFFFFFF);
			}
		}
		var png = new ByteArrayOutputStream();
		ImageIO.write(image, "png", png);
		return png.toByteArray();
	}

}
