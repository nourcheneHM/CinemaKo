package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.cinema.booking.BookingRepository.SeatSales;
import com.cinema.booking.BookingRepository.Showing;
import com.cinema.mail.Formats;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Everything is about the showings that start in the chosen period, and counts paid bookings only. Admins only, see SecurityConfig. */
@RestController
class AnalyticsController {

	enum Period { LAST_7_DAYS, LAST_30_DAYS, UPCOMING, ALL }

	record FilmSales(Long movieId, String title, BigDecimal revenue, long soldSeats, long showings) {
	}

	/** hour is when the film starts, on the cinema's own clock. */
	record HourSales(int hour, long soldSeats, long showings) {
	}

	record HallSales(String name, long showings, List<SeatSales> seats) {
	}

	record AnalyticsDto(List<FilmSales> films, List<HourSales> hours, List<HallSales> halls, List<Showing> showings) {
	}

	private static final Instant FOREVER = Instant.parse("9999-01-01T00:00:00Z");

	private final BookingRepository bookings;

	AnalyticsController(BookingRepository bookings) {
		this.bookings = bookings;
	}

	// shortcut: adds up every showing of the period in memory; let the database group them past about 50,000
	@GetMapping("/api/admin/analytics")
	AnalyticsDto analytics(@RequestParam Period period) {
		Instant now = Instant.now();
		Instant from = switch (period) {
			case LAST_7_DAYS -> now.minus(Duration.ofDays(7));
			case LAST_30_DAYS -> now.minus(Duration.ofDays(30));
			case UPCOMING -> now;
			case ALL -> Instant.EPOCH;
		};
		Instant to = period == Period.LAST_7_DAYS || period == Period.LAST_30_DAYS ? now : FOREVER;
		var showings = bookings.findShowings(from, to);
		return new AnalyticsDto(films(showings), hours(showings), halls(showings, bookings.findSeatSales(from, to)), showings);
	}

	private static List<FilmSales> films(List<Showing> showings) {
		return showings.stream().collect(Collectors.groupingBy(Showing::movieId)).values().stream()
			.map(film -> new FilmSales(film.getFirst().movieId(), film.getFirst().movieTitle(),
					film.stream().map(Showing::revenue).reduce(BigDecimal.ZERO, BigDecimal::add), soldSeats(film), film.size()))
			.sorted(Comparator.comparing(FilmSales::revenue).reversed().thenComparing(FilmSales::title))
			.toList();
	}

	/** Without gaps from the first to the last hour, so a quiet hour shows up as one. */
	private static List<HourSales> hours(List<Showing> showings) {
		var byHour = showings.stream().collect(Collectors.groupingBy(showing -> showing.startsAt().atZone(Formats.ZONE).getHour()));
		var hours = byHour.keySet().stream().mapToInt(Integer::intValue).summaryStatistics();
		return IntStream.rangeClosed(hours.getMin(), hours.getMax()) // empty without showings
			.mapToObj(hour -> {
				var showingsThen = byHour.getOrDefault(hour, List.of());
				return new HourSales(hour, soldSeats(showingsThen), showingsThen.size());
			})
			.toList();
	}

	private static List<HallSales> halls(List<Showing> showings, List<SeatSales> seats) {
		var showingsPerHall = showings.stream().collect(Collectors.groupingBy(Showing::hallName, Collectors.counting()));
		return seats.stream().collect(Collectors.groupingBy(SeatSales::hallName)).entrySet().stream()
			.map(hall -> new HallSales(hall.getKey(), showingsPerHall.getOrDefault(hall.getKey(), 0L), hall.getValue()))
			.sorted(Comparator.comparing(HallSales::name))
			.toList();
	}

	private static long soldSeats(List<Showing> showings) {
		return showings.stream().mapToLong(Showing::soldSeats).sum();
	}

}
