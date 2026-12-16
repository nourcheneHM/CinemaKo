package com.cinema.demo;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.cinema.mail.Formats;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * A cinema with two months behind it and three weeks of programme, for demonstrations. Runs only with the profile "seed"
 * (start.ps1 -Seed). It only adds what is missing, so it can run again at any time and never touches what is there.
 * The accounts and codes are listed in the README.
 */
@Component
@Profile("seed")
class DemoSeed implements ApplicationRunner {

	static final String EMAIL = "demo@cinema.local";
	static final String STAFF = "staff@cinema.local";
	static final String GIFT_CARD = "GIFT-DEMO-CINE-2026";
	static final int DAYS = 21;

	private static final Logger log = LoggerFactory.getLogger(DemoSeed.class);
	// 3h30 apart, so that the longest of our films fits
	private static final List<LocalTime> SLOTS = List.of(LocalTime.of(14, 0), LocalTime.of(17, 30), LocalTime.of(21, 0), LocalTime.of(11, 0));
	// The small hall used to start at other times, so that the busiest hours say more
	private static final List<LocalTime> OLD_SLOTS = List.of(LocalTime.of(13, 0), LocalTime.of(16, 0), LocalTime.of(19, 0), LocalTime.of(22, 0));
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
	private final DemoAudience audience;
	private final PasswordEncoder passwordEncoder;
	private final String password;
	private final String frontendUrl;

	DemoSeed(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, @Value("${app.demo-password}") String password,
			@Value("${app.frontend-url}") String frontendUrl) {
		this.db = JdbcClient.create(jdbc);
		this.audience = new DemoAudience(jdbc);
		this.passwordEncoder = passwordEncoder;
		this.password = password;
		this.frontendUrl = frontendUrl;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments arguments) {
		if (frontendUrl.startsWith("https://")) {
			throw new IllegalStateException("FRONTEND_URL is a public address. The demo accounts all share one password, so seed only a local copy");
		}
		if (password.length() < 10) {
			throw new IllegalStateException("Set DEMO_PASSWORD in .env to at least 10 characters before seeding");
		}
		// The same lock as ShowtimeRepository.lockSchedule, so nobody changes the halls in between
		db.sql("LOCK TABLE showtimes IN SHARE ROW EXCLUSIVE MODE").update();
		var today = LocalDate.now(Formats.ZONE);
		addFilms(today);
		var halls = db.sql("SELECT id FROM halls ORDER BY id").query(Long.class).list();
		// Films with a release date still to come are the "Coming soon" ones
		var films = db.sql("SELECT id FROM movies WHERE event_id IS NULL AND (release_date IS NULL OR release_date <= ?) ORDER BY id")
			.param(today).query(Long.class).list();
		if (halls.isEmpty() || films.isEmpty()) {
			throw new IllegalStateException("There are no halls or films to show");
		}
		addCodes(today);
		String hash = passwordEncoder.encode(password);
		audience.addCustomers(hash);
		db.sql("INSERT INTO users (email, password_hash, role, name, email_verified) VALUES (?, ?, 'STAFF', 'Sami Gharbi', TRUE) ON CONFLICT DO NOTHING")
			.params(STAFF, hash).update();
		int events = addEvents(today, halls); // before the films, which take every slot that is left
		long customer = addCustomer(today, halls, films, hash);
		addHallRequests(today, halls, customer);
		int showtimes = addShowtimes(today, halls, films) + addPastShowtimes(today, halls, films);
		addPlans(customer, today);
		addFullShowings(customer, today);
		audience.fillShowings(today);
		audience.addReviews(films);
		log.info("Added {} showtimes and {} events. Demo customer: {}, staff: {}, password DEMO_PASSWORD from .env", showtimes, events, EMAIL, STAFF);
	}

	private void addFilms(LocalDate today) {
		for (var film : DemoFilms.FILMS) {
			db.sql("""
					INSERT INTO movies (title, description, genre, duration_minutes, moods, tmdb_id, trailer_url, release_date)
					SELECT :title, :description, :genre, :minutes, string_to_array(:moods, ','), :tmdbId, :trailer, CAST(:release AS DATE)
					WHERE NOT EXISTS (SELECT 1 FROM movies WHERE title = :title)
					""").param("title", film.title()).param("description", film.description()).param("genre", film.genre()).param("minutes", film.minutes())
				.param("moods", film.moods()).param("tmdbId", film.tmdbId()).param("trailer", "https://www.youtube.com/watch?v=" + film.youtubeId())
				.param("release", film.comingIn() == null ? null : today.plusDays(film.comingIn()).toString()).update();
		}
	}

	private void addCodes(LocalDate today) {
		db.sql("""
				INSERT INTO promo_codes (code, percent, amount, expires_on, max_uses) VALUES ('CINEMAKO10', 10, NULL, NULL, 500),
				    ('FAMILLE5', NULL, 5, NULL, NULL), ('ETUDIANT20', 20, NULL, CAST(:today AS DATE) + 60, 200),
				    ('RENTREE15', 15, NULL, CAST(:today AS DATE) - 45, 100)
				ON CONFLICT DO NOTHING
				""").param("today", today.toString()).update();
	}

	/** The next film is always the one with the fewest showings, so new films get their share. */
	private int addShowtimes(LocalDate today, List<Long> halls, List<Long> films) {
		Map<Long, Integer> showings = new HashMap<>();
		films.forEach(film -> showings.put(film, db.sql("SELECT count(*) FROM showtimes WHERE movie_id = ? AND starts_at > now()")
			.param(film).query(Integer.class).single()));
		int added = 0;
		for (var day = today; day.isBefore(today.plusDays(DAYS)); day = day.plusDays(1)) {
			for (int slot = 0; slot < SLOTS.size(); slot++) {
				for (long hall : halls) {
					Instant start = at(day, SLOTS.get(slot));
					var inOrder = films.stream().sorted(Comparator.comparing(showings::get)).toList();
					var film = addFirstFitting(inOrder, hall, start, priceOf(slot));
					film.ifPresent(id -> showings.merge(id, 1, Integer::sum));
					added += film.isPresent() ? 1 : 0;
				}
			}
		}
		return added;
	}

	/** Some films more often than others. */
	private int addPastShowtimes(LocalDate today, List<Long> halls, List<Long> films) {
		int added = 0;
		for (var day = today.minusDays(DemoAudience.PAST_DAYS); day.isBefore(today); day = day.plusDays(1)) {
			for (int hall = 0; hall < halls.size(); hall++) {
				for (int slot = 0; slot < SLOTS.size(); slot++) {
					var random = DemoAudience.random(day.toEpochDay() * 100 + hall * 10 + slot);
					var draw = new HashMap<Long, Double>();
					films.forEach(film -> draw.put(film, Math.pow(random.nextDouble(), 1 + film % 4)));
					var inOrder = films.stream().sorted(Comparator.comparing(draw::get).reversed()).toList();
					var time = hall == 0 ? SLOTS.get(slot) : OLD_SLOTS.get(slot);
					added += addFirstFitting(inOrder, halls.get(hall), at(day, time), hall == 0 ? priceOf(slot) : slot < 2 ? MATINEE : EVENING).isPresent() ? 1 : 0;
				}
			}
		}
		return added;
	}

	/** Returns the film, or nothing if the hall is in use. */
	private Optional<Long> addFirstFitting(List<Long> films, long hall, Instant start, BigDecimal price) {
		return isTaken(hall, start, 1) ? Optional.empty()
				: films.stream().filter(film -> addShowtime(film, hall, start, price).isPresent()).findFirst();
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

	/** The demo customer with what they did in the past. */
	private long addCustomer(LocalDate today, List<Long> halls, List<Long> films, String hash) {
		var existing = db.sql("SELECT id FROM users WHERE email = ?").param(EMAIL).query(Long.class).optional();
		if (existing.isPresent()) {
			addGiftCard(existing.get());
			return existing.get();
		}
		long user = insert("""
				INSERT INTO users (email, password_hash, role, name, email_verified, created_at)
				VALUES (?, ?, 'CUSTOMER', 'Leïla Ben Salah', TRUE, now() - INTERVAL '70 days') RETURNING id
				""", EMAIL, hash);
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
				SELECT ?, id, TRUE FROM movies WHERE title IN ('Amélie', 'Coco')
				    OR id IN (SELECT id FROM movies WHERE event_id IS NULL ORDER BY release_date, id LIMIT 3)
				ON CONFLICT (user_id, movie_id) DO UPDATE SET on_watchlist = TRUE
				""").param(user).update();
		addGiftCard(user);
		return user;
	}

	private void addGiftCard(long buyer) {
		db.sql("INSERT INTO gift_cards (buyer_id, amount, code, paid_at) VALUES (?, 100, ?, now()) ON CONFLICT DO NOTHING").params(buyer, GIFT_CARD).update();
	}

	/** What lies ahead of the demo customer. A later run adds new plans once these are over. */
	private void addPlans(long user, LocalDate today) {
		if (!exists("SELECT 1 FROM bookings b JOIN showtimes st ON st.id = b.showtime_id WHERE b.user_id = ? AND b.status = 'PAID' AND st.starts_at > now()", user)) {
			book(user, "m.event_id IS NULL", at(today.plusDays(1), SLOTS.get(1)), "Duo combo");
			book(user, "m.event_id IS NULL", at(today.plusDays(3), SLOTS.get(0)), null);
			book(user, "m.event_id IS NOT NULL", Instant.now(), null);
		}
	}

	/** Mornings before the first film and on days without our own events, so that all of them can be approved. */
	private void addHallRequests(LocalDate today, List<Long> halls, long customer) {
		var free = new ArrayList<Instant>();
		for (var day = today.plusDays(2); free.size() < 7; day = day.plusDays(1)) {
			Instant start = at(day, LocalTime.of(9, 0));
			if (!EVENTS.stream().map(WeeklyEvent::day).toList().contains(day.getDayOfWeek()) && !isTaken(halls.getLast(), start, 120)) {
				free.add(start);
			}
		}
		if (!exists("SELECT 1 FROM hall_requests WHERE user_id = ? AND starts_at > now() AND status = 'APPROVED'", customer)) {
			requestHall(customer, halls.getLast(), free.get(0), 18, "Projection privée pour mon équipe, avec un petit discours avant le film.", "APPROVED",
					"Avec plaisir. La salle est prête dès 8 h 30 et le micro sera installé.");
		}
		if (!exists("SELECT 1 FROM hall_requests WHERE user_id = ? AND starts_at > now() AND status = 'PENDING'", customer)) {
			requestHall(customer, halls.getLast(), free.get(4), 25, "Anniversaire de ma fille : un dessin animé et un goûter pour 25 invités.", "PENDING", null);
		}
		if (!exists("SELECT 1 FROM hall_requests r JOIN users u ON u.id = r.user_id WHERE u.email LIKE ? AND r.starts_at > now()", "%" + DemoAudience.DOMAIN)) {
			requestHall(someone(0), halls.getFirst(), free.get(1), 80, "Avant-première d’un court métrage étudiant, avec les équipes du film.", "PENDING", null);
			requestHall(someone(7), halls.getLast(), free.get(2), 30, "Réunion annuelle de notre association. Il nous faut un projecteur et un micro.", "PENDING", null);
			requestHall(someone(15), halls.getFirst(), free.get(3), 120, "Séance scolaire pour quatre classes de primaire.", "PENDING", null);
			requestHall(someone(22), halls.getFirst(), free.get(5), 60, "Conférence sur le cinéma tunisien, suivie d’un débat.", "APPROVED", "C’est noté, à bientôt !");
			requestHall(someone(11), halls.getLast(), free.get(6), 70, "Fête d’entreprise avec projection.", "REJECTED", "Le Studio n’a que 48 places. La grande salle est libre le même jour.");
		}
	}

	private void requestHall(long user, long hall, Instant start, int guests, String message, String status, String note) {
		db.sql("""
				INSERT INTO hall_requests (user_id, hall_id, starts_at, ends_at, guest_count, message, status, admin_note, created_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, now() - INTERVAL '1 day')
				""").params(user, hall, start.atOffset(ZoneOffset.UTC), start.plus(Duration.ofHours(2)).atOffset(ZoneOffset.UTC), guests, message, status, note)
			.update();
	}

	/** One of the customers of DemoAudience. */
	private long someone(int i) {
		return db.sql("SELECT id FROM users WHERE email = ?").param(DemoAudience.emailOf(DemoAudience.NAMES.get(i))).query(Long.class).single();
	}

	/** One showing without a free seat, where the demo customer is third in the queue, and one with only 5 seats left. */
	private void addFullShowings(long customer, LocalDate today) {
		if (!exists("SELECT 1 FROM waitlist w JOIN showtimes st ON st.id = w.showtime_id WHERE w.user_id = ? AND st.starts_at > now()", customer)) {
			nextEvening(customer, at(today.plusDays(2), SLOTS.get(1))).ifPresent(showtime -> {
				audience.sellOut(showtime, 0);
				var others = db.sql("""
						SELECT id FROM users WHERE email LIKE ? AND id NOT IN (SELECT user_id FROM bookings WHERE showtime_id = ?) ORDER BY id LIMIT 2
						""").params("%" + DemoAudience.DOMAIN, showtime).query(Long.class).list();
				for (long user : List.of(others.get(0), others.get(1), customer)) {
					db.sql("INSERT INTO waitlist (showtime_id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING").params(showtime, user).update();
				}
			});
		}
		if (!exists("SELECT 1 FROM showtimes st WHERE st.starts_at > now() AND " + FREE_SEATS + " BETWEEN 1 AND 8")) {
			nextEvening(customer, at(today.plusDays(1), SLOTS.get(1))).ifPresent(showtime -> audience.sellOut(showtime, 5));
		}
	}

	private static final String FREE_SEATS = """
			((SELECT count(*) FROM seats s WHERE s.hall_id = st.hall_id) - (SELECT count(*) FROM booking_seats bs WHERE bs.showtime_id = st.id))
			""";

	/** In the smallest hall, where thirty customers are enough to fill it. */
	private Optional<Long> nextEvening(long customer, Instant from) {
		return db.sql("""
				SELECT st.id FROM showtimes st JOIN movies m ON m.id = st.movie_id
				WHERE m.event_id IS NULL AND st.starts_at >= :from AND EXTRACT(HOUR FROM st.starts_at AT TIME ZONE :zone) >= 17
				  AND st.hall_id = (SELECT hall_id FROM seats GROUP BY hall_id ORDER BY count(*), hall_id LIMIT 1)
				  AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.showtime_id = st.id AND (b.user_id = :customer OR b.status = 'HELD'))
				  AND NOT EXISTS (SELECT 1 FROM waitlist w WHERE w.showtime_id = st.id)
				ORDER BY st.starts_at LIMIT 1
				""").param("from", from.atOffset(ZoneOffset.UTC)).param("zone", Formats.ZONE.getId()).param("customer", customer).query(Long.class).optional();
	}

	/** Two seats for the next showing that fits. */
	private void book(long user, String which, Instant from, String snack) {
		db.sql("""
				SELECT st.id FROM showtimes st JOIN movies m ON m.id = st.movie_id
				WHERE %s AND st.starts_at >= ? AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.showtime_id = st.id AND b.user_id = ?)
				ORDER BY st.starts_at, st.id LIMIT 1
				""".formatted(which)).params(from.atOffset(ZoneOffset.UTC), user).query(Long.class).optional()
			// Paid days ago, so that the reminder goes out a day before
			.ifPresent(showtime -> addBooking(user, showtime, 2, snack, Instant.now().minus(Duration.ofDays(3)), null));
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

	/** Empty if the hall is in use at that time, or asked for. */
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
				    WHERE r.hall_id = :hall AND r.status IN ('APPROVED', 'PENDING') AND r.starts_at < :end AND r.ends_at > :start)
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
