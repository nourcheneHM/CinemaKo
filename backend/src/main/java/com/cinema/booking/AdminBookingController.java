package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import com.cinema.booking.BookingRepository.SeatRow;
import com.cinema.booking.BookingRepository.Showing;
import com.cinema.mail.Formats;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Access is restricted to ADMIN in SecurityConfig. */
@RestController
@RequestMapping("/api/admin")
class AdminBookingController {

	/** Sales and showings of today, in the cinema's own time zone. */
	record DashboardDto(BigDecimal sales, long bookings, List<Showing> showings) {
	}

	record AdminBookingDto(Long id, String email, String movieTitle, String hallName, Instant startsAt,
			Booking.Status status, BigDecimal total, Instant paidAt, Instant ticketUsedAt, String seats) {
	}

	private final BookingRepository bookings;

	AdminBookingController(BookingRepository bookings) {
		this.bookings = bookings;
	}

	@GetMapping("/dashboard")
	DashboardDto dashboard() {
		var today = LocalDate.now(Formats.ZONE);
		Instant from = today.atStartOfDay(Formats.ZONE).toInstant();
		Instant to = today.plusDays(1).atStartOfDay(Formats.ZONE).toInstant();
		var sales = bookings.findSales(from, to);
		return new DashboardDto(sales.total() == null ? BigDecimal.ZERO : sales.total(), sales.bookings(),
				bookings.findShowings(from, to));
	}

	// shortcut: sends every booking and the browser pages through them; page on the server past about 10,000
	@GetMapping("/bookings")
	List<AdminBookingDto> bookings() {
		var seats = bookings.findAllSeats().stream().collect(Collectors.groupingBy(SeatRow::bookingId,
				Collectors.mapping(seat -> seat.rowLabel() + seat.number(), Collectors.joining(", "))));
		return bookings.findAllRows().stream()
			.map(row -> new AdminBookingDto(row.id(), row.email(), row.movieTitle(), row.hallName(), row.startsAt(),
					row.status(), row.total(), row.paidAt(), row.ticketUsedAt(), seats.getOrDefault(row.id(), "")))
			.toList();
	}

}
