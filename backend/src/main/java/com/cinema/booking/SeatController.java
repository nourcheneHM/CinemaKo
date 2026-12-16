package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.cinema.auth.AuthRateLimiter;
import com.cinema.booking.BookingRepository.TakenSeat;
import com.cinema.catalog.SeatRepository;
import com.cinema.catalog.SeatType;
import com.cinema.catalog.ShowtimeRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/showtimes/{showtimeId}")
class SeatController {

	enum SeatStatus { FREE, HELD, BOOKED }

	record SeatDto(Long id, String rowLabel, int number, SeatType type, SeatStatus status, BigDecimal price,
			Long pairId, double x, double y, double z) {
	}

	record HoldRequest(@NotEmpty @Size(max = 10) Set<@NotNull Long> seatIds) {
	}

	record HoldDto(Long bookingId, Instant expiresAt, BigDecimal total) {
	}

	private final HoldService holds;
	private final BookingRepository bookings;
	private final ShowtimeRepository showtimes;
	private final SeatRepository seats;
	private final AuthRateLimiter rateLimiter;

	SeatController(HoldService holds, BookingRepository bookings, ShowtimeRepository showtimes, SeatRepository seats,
			AuthRateLimiter rateLimiter) {
		this.holds = holds;
		this.bookings = bookings;
		this.showtimes = showtimes;
		this.seats = seats;
		this.rateLimiter = rateLimiter;
	}

	@GetMapping("/seats")
	List<SeatDto> seats(@PathVariable Long showtimeId) {
		var showtime = showtimes.findById(showtimeId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		var taken = bookings.findTakenSeats(showtimeId, Instant.now()).stream()
			.collect(Collectors.toMap(TakenSeat::seatId,
					seat -> seat.status() == Booking.Status.HELD ? SeatStatus.HELD : SeatStatus.BOOKED));
		return seats.findByHallIdOrderByRowLabelAscNumberAsc(showtime.getHallId()).stream()
			.map(seat -> new SeatDto(seat.getId(), seat.getRowLabel(), seat.getNumber(), seat.getType(),
					taken.getOrDefault(seat.getId(), SeatStatus.FREE), seat.getType().price(showtime.getBasePrice()),
					seat.getPairId(), seat.getX(), seat.getY(), seat.getZ()))
			.toList();
	}

	@PostMapping("/holds")
	@ResponseStatus(HttpStatus.CREATED)
	HoldDto hold(@PathVariable Long showtimeId, @Valid @RequestBody HoldRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		rateLimiter.check("hold", jwt.getSubject()); // each one sends an email and blocks seats
		Booking booking = holds.hold(showtimeId, request.seatIds(), Long.valueOf(jwt.getSubject()));
		return new HoldDto(booking.getId(), booking.getHoldExpiresAt(), booking.getTotal());
	}

	@DeleteMapping("/holds/{bookingId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void release(@PathVariable Long showtimeId, @PathVariable Long bookingId, @AuthenticationPrincipal Jwt jwt) {
		holds.release(bookingId, showtimeId, Long.valueOf(jwt.getSubject()));
	}

}
