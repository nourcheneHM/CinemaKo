package com.cinema.demo;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.cinema.mail.Formats;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * A programme for the next 14 days and a customer with a history, for demonstrations. Runs only with the profile "seed"
 * (start.ps1 -Seed). It only adds what is missing, so it can run again at any time and never touches what is there.
 */
@Component
@Profile("seed")
class DemoSeed implements ApplicationRunner {

	static final String EMAIL = "demo@cinema.local";
	static final int DAYS = 14;

	private static final Logger log = LoggerFactory.getLogger(DemoSeed.class);
	// 3h30 apart, so that the longest of our films fits
	private static final List<LocalTime> SLOTS = List.of(LocalTime.of(14, 0), LocalTime.of(17, 30), LocalTime.of(21, 0));
	private static final BigDecimal MATINEE = new BigDecimal("9.00");
	private static final BigDecimal EVENING = new BigDecimal("12.00");

	/** Every week on this day. hall is an index into the halls, or null for an event outside them. */
	private record WeeklyEvent(DayOfWeek day, LocalTime time, Integer hall, int minutes, BigDecimal price, String title, String description) {
	}

	private static final List<WeeklyEvent> EVENTS = List.of(
			new WeeklyEvent(DayOfWeek.SATURDAY, LocalTime.of(10, 30), 1, 90, new BigDecimal("8.00"), "Atelier animation pour les enfants",
					"Les enfants créent leur propre film d’animation image par image, puis le découvrent sur grand écran. Dès 7 ans."),
			new WeeklyEvent(DayOfWeek.SUNDAY, LocalTime.of(10, 30), 0, 120, new BigDecimal("6.00"), "Ciné-café du dimanche",
					"Un café, des extraits de grands classiques et une discussion avec le public."),
			new WeeklyEvent(DayOfWeek.WEDNESDAY, LocalTime.of(20, 45), 1, 150, new BigDecimal("10.00"), "Soirée quiz science-fiction",
					"Cinq manches de questions, des extraits à reconnaître et des places de cinéma à gagner."),
			new WeeklyEvent(DayOfWeek.FRIDAY, LocalTime.of(18, 0), null, 0, null, "Courts métrages en plein air",
					"Une sélection de courts métrages tunisiens, projetée devant le cinéma. Entrée libre."));

	/** A past evening of the demo customer. film counts through the films on show. */
	private record Visit(int daysAgo, int slot, int film, int seats, String snack, Integer stars) {
	}

	private static final List<Visit> VISITS = List.of(new Visit(58, 2, 0, 2, "Duo combo", 5), new Visit(47, 1, 1, 2, null, 4),
			new Visit(36, 1, 2, 1, "Solo combo", 5), new Visit(27, 2, 3, 2, null, 4), new Visit(19, 0, 4, 2, "Salted popcorn", 5),
			new Visit(11, 2, 0, 1, null, null));

	private final JdbcClient db;
	private final PasswordEncoder passwordEncoder;
	private final String password;

	DemoSeed(JdbcClient db, PasswordEncoder passwordEncoder, @Value("${app.demo-password}") String password) {
		this.db = db;
		this.passwordEncoder = passwordEncoder;
		this.password = password;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments arguments) {
		if (password.length() < 10) {
			throw new IllegalStateException("Set DEMO_PASSWORD in .env to at least 10 characters before seeding");
		}
		// The same lock as ShowtimeRepository.lockSchedule, so nobody changes the halls in between
		db.sql("LOCK TABLE showtimes IN SHARE ROW EXCLUSIVE MODE").update();
		var today = LocalDate.now(Formats.ZONE);
		var halls = db.sql("SELECT id FROM halls ORDER BY id").query(Long.class).list();
		// Films with a release date are the "Coming soon" ones
		var films = db.sql("SELECT id FROM movies WHERE event_id IS NULL AND release_date IS NULL ORDER BY id").query(Long.class).list();
		if (halls.isEmpty() || films.isEmpty()) {
			throw new IllegalStateException("There are no halls or films to show");
		}
		int events = addEvents(today, halls); // before the films, which take every slot that is left
		int showtimes = addShowtimes(today, halls, films);
		db.sql("INSERT INTO promo_codes (code, percent, max_uses) VALUES ('CINEMAKO10', 10, 500) ON CONFLICT DO NOTHING").update();
		addCustomer(today, halls, films);
		log.info("Added {} showtimes and {} events. Demo customer: {}, password DEMO_PASSWORD from .env", showtimes, events, EMAIL);
	}

	private int addShowtimes(LocalDate today, List<Long> halls, List<Long> films) {
		int added = 0;
		for (var day = today; day.isBefore(today.plusDays(DAYS)); day = day.plusDays(1)) {
			for (int hall = 0; hall < halls.size(); hall++) {
				for (int slot = 0; slot < SLOTS.size(); slot++) {
					long film = films.get((int) ((day.toEpochDay() + slot + hall * 2) % films.size()));
					Instant start = at(day, SLOTS.get(slot));
					if (start.isAfter(Instant.now()) && addShowtime(film, halls.get(hall), start, priceOf(slot)).isPresent()) {
						added++;
					}
				}
			}
		}
		return added;
	}

	/** Like AdminCatalogController.saveEvent: an event in a hall is sold through a hidden film with one showtime. */
	private int addEvents(LocalDate today, List<Long> halls) {
		int added = 0;
		for (var day = today; day.isBefore(today.plusDays(DAYS)); day = day.plusDays(1)) {
			for (var event : EVENTS) {
				Instant start = at(day, event.time());
				Long hall = event.hall() == null ? null : halls.get(event.hall() % halls.size());
				if (event.day() != day.getDayOfWeek() || !start.isAfter(Instant.now()) || eventExists(event.title(), start)
						|| hall != null && isTaken(hall, start, event.minutes())) {
					continue;
				}
				long id = insert("INSERT INTO events (title, description, hall_id, starts_at) VALUES (?, ?, ?, ?) RETURNING id", event.title(),
						event.description(), hall, start.atOffset(ZoneOffset.UTC));
				if (hall != null) {
					long film = insert("""
							INSERT INTO movies (title, description, genre, duration_minutes, event_id) VALUES (?, ?, 'Event', ?, ?) RETURNING id
							""", event.title(), event.description(), event.minutes(), id);
					addShowtime(film, hall, start, event.price()).orElseThrow();
				}
				added++;
			}
		}
		return added;
	}

	private void addCustomer(LocalDate today, List<Long> halls, List<Long> films) {
		var now = Instant.now();
		var existing = db.sql("SELECT id FROM users WHERE email = ?").param(EMAIL).query(Long.class).optional();
		long user = existing.orElseGet(() -> insert("INSERT INTO users (email, password_hash, role, name, email_verified) VALUES (?, ?, 'CUSTOMER', 'Leïla Ben Salah', TRUE) RETURNING id",
				EMAIL, passwordEncoder.encode(password)));
		if (existing.isEmpty()) {
			for (var visit : VISITS) {
				Instant start = at(today.minusDays(visit.daysAgo()), SLOTS.get(visit.slot()));
				long film = films.get(visit.film() % films.size());
				// Later on, the programme itself already has a film at that time
				findShowtime(halls.getFirst(), start).or(() -> addShowtime(film, halls.getFirst(), start, priceOf(visit.slot()))).ifPresent(showtime -> {
					addBooking(user, showtime, visit.seats(), visit.snack(), start.minus(Duration.ofDays(2)), start.minus(Duration.ofMinutes(10)));
					if (visit.stars() != null) {
						db.sql("INSERT INTO film_notes (user_id, movie_id, stars) SELECT ?, movie_id, ? FROM showtimes WHERE id = ? ON CONFLICT DO NOTHING")
							.params(user, visit.stars(), showtime).update();
					}
				});
			}
			db.sql("""
					INSERT INTO film_notes (user_id, movie_id, on_watchlist)
					SELECT ?, id, TRUE FROM movies WHERE event_id IS NULL ORDER BY release_date, id LIMIT 3
					ON CONFLICT (user_id, movie_id) DO UPDATE SET on_watchlist = TRUE
					""").param(user).update();
		}
		// These two lie in the future, so a later run adds new ones
		if (!exists("SELECT 1 FROM bookings b JOIN showtimes st ON st.id = b.showtime_id WHERE b.user_id = ? AND b.status = 'PAID' AND st.starts_at > now()", user)) {
			book(user, "m.event_id IS NULL AND st.starts_at > now() + INTERVAL '26 hours'", "Duo combo", now);
			book(user, "m.event_id IS NULL AND st.starts_at > now() + INTERVAL '5 days'", null, now);
			book(user, "m.event_id IS NOT NULL AND st.starts_at > now()", null, now);
		}
		if (!exists("SELECT 1 FROM hall_requests WHERE user_id = ? AND starts_at > now()", user)) {
			// A morning without films or our own events, so that it can be approved
			var day = today.plusDays(10);
			while (EVENTS.stream().map(WeeklyEvent::day).toList().contains(day.getDayOfWeek())) {
				day = day.plusDays(1);
			}
			insert("INSERT INTO hall_requests (user_id, hall_id, starts_at, ends_at, guest_count, message) VALUES (?, ?, ?, ?, 25, ?) RETURNING id",
					user, halls.getLast(), at(day, LocalTime.of(9, 0)).atOffset(ZoneOffset.UTC), at(day, LocalTime.of(12, 0)).atOffset(ZoneOffset.UTC),
					"Anniversaire de ma fille : un dessin animé et un goûter pour 25 invités.");
		}
	}

	/** Two seats for the next showing that fits. */
	private void book(long user, String which, String snack, Instant now) {
		db.sql("""
				SELECT st.id FROM showtimes st JOIN movies m ON m.id = st.movie_id
				WHERE %s AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.showtime_id = st.id AND b.user_id = ?)
				ORDER BY st.starts_at, st.id LIMIT 1
				""".formatted(which)).param(user).query(Long.class).optional()
			.ifPresent(showtime -> addBooking(user, showtime, 2, snack, now, null));
	}

	/** Paid, with standard seats (their price is the showtime's own). used is null for a ticket that wasn't scanned yet. */
	private void addBooking(long user, long showtime, int seatCount, String snack, Instant paidAt, Instant used) {
		var seats = db.sql("""
				SELECT s.id FROM seats s JOIN showtimes st ON st.hall_id = s.hall_id
				WHERE st.id = :showtime AND s.type = 'STANDARD'
				  AND NOT EXISTS (SELECT 1 FROM booking_seats bs WHERE bs.showtime_id = st.id AND bs.seat_id = s.id)
				ORDER BY s.row_label <> 'D', s.row_label, s.number LIMIT :count
				""").param("showtime", showtime).param("count", seatCount).query(Long.class).list();
		if (seats.size() < seatCount) {
			return; // sold out
		}
		// The same lock as BookingRepository.lockInvoiceNumbers, so that numbers stay without gaps
		db.sql("SELECT 1 FROM pg_advisory_xact_lock(hashtext('invoice_number'))").query(Integer.class).single();
		long booking = db.sql("""
				INSERT INTO bookings (user_id, showtime_id, status, total, created_at, paid_at, invoice_number, ticket_used_at, pickup_code, snacks_collected_at)
				SELECT :user, st.id, 'PAID', st.base_price * :count + coalesce(sn.price, 0), :paidAt, :paidAt,
				       (SELECT coalesce(max(invoice_number), 0) + 1 FROM bookings), :used,
				       CASE WHEN sn.id IS NOT NULL THEN translate(upper(substr(md5(random()::text), 1, 6)), '01', 'XY') END,
				       CASE WHEN sn.id IS NOT NULL THEN CAST(:used AS TIMESTAMPTZ) END
				FROM showtimes st LEFT JOIN snacks sn ON sn.id = (SELECT min(id) FROM snacks WHERE name = :snack)
				WHERE st.id = :showtime RETURNING id
				""").param("user", user).param("showtime", showtime).param("count", seatCount).param("snack", snack)
			.param("paidAt", paidAt.atOffset(ZoneOffset.UTC)).param("used", used == null ? null : used.atOffset(ZoneOffset.UTC))
			.query(Long.class).single();
		for (Long seat : seats) {
			db.sql("INSERT INTO booking_seats (booking_id, showtime_id, seat_id, price) SELECT ?, id, ?, base_price FROM showtimes WHERE id = ?")
				.params(booking, seat, showtime).update();
		}
		db.sql("""
				INSERT INTO booking_snacks (booking_id, snack_id, name, price, quantity, points)
				SELECT ?, id, name, price, 1, 0 FROM snacks WHERE id = (SELECT min(id) FROM snacks WHERE name = ?)
				""").params(booking, snack).update();
	}

	private Optional<Long> findShowtime(long hall, Instant start) {
		return db.sql("SELECT s.id FROM showtimes s JOIN movies m ON m.id = s.movie_id WHERE s.hall_id = ? AND s.starts_at = ? AND m.event_id IS NULL")
			.params(hall, start.atOffset(ZoneOffset.UTC)).query(Long.class).optional();
	}

	/** Empty if the hall is in use at that time. */
	private Optional<Long> addShowtime(long film, long hall, Instant start, BigDecimal price) {
		int minutes = db.sql("SELECT duration_minutes FROM movies WHERE id = ?").param(film).query(Integer.class).single();
		return isTaken(hall, start, minutes) ? Optional.empty()
				: Optional.of(insert("INSERT INTO showtimes (movie_id, hall_id, starts_at, base_price) VALUES (?, ?, ?, ?) RETURNING id",
						film, hall, start.atOffset(ZoneOffset.UTC), price));
	}

	private boolean isTaken(long hall, Instant start, int minutes) {
		return db.sql("""
				SELECT EXISTS (
				    SELECT 1 FROM showtimes s JOIN movies m ON m.id = s.movie_id
				    WHERE s.hall_id = :hall AND s.starts_at < :end AND s.starts_at + m.duration_minutes * INTERVAL '1 minute' > :start)
				OR EXISTS (
				    SELECT 1 FROM hall_requests r
				    WHERE r.hall_id = :hall AND r.status = 'APPROVED' AND r.starts_at < :end AND r.ends_at > :start)
				""").param("hall", hall).param("start", start.atOffset(ZoneOffset.UTC))
			.param("end", start.plus(Duration.ofMinutes(minutes)).atOffset(ZoneOffset.UTC)).query(Boolean.class).single();
	}

	private boolean eventExists(String title, Instant start) {
		return exists("SELECT 1 FROM events WHERE title = ? AND starts_at = ?", title, start.atOffset(ZoneOffset.UTC));
	}

	private boolean exists(String sql, Object... params) {
		return db.sql("SELECT EXISTS (" + sql + ")").params(params).query(Boolean.class).single();
	}

	private long insert(String sql, Object... params) {
		return db.sql(sql).params(params).query(Long.class).single();
	}

	private static BigDecimal priceOf(int slot) {
		return slot == 0 ? MATINEE : EVENING;
	}

	private static Instant at(LocalDate day, LocalTime time) {
		return day.atTime(time).atZone(Formats.ZONE).toInstant();
	}

}
