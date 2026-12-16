package com.cinema.demo;

import java.util.List;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/** Runs against whatever the dev database holds, and rolls back. */
@SpringBootTest
@Transactional
class DemoSeedTests {

	private static final String PASSWORD = "demo-test-password";
	private static final String USER = " user_id = (SELECT id FROM users WHERE email = '" + DemoSeed.EMAIL + "')";

	@Autowired JdbcClient db;
	@Autowired PasswordEncoder passwords;

	@Test
	void runningAgainAddsNothing() {
		startWithoutDemoCustomer();
		long overlaps = overlaps();
		seed();
		var first = counts();
		seed();
		assertThat(counts()).isEqualTo(first);
		assertThat(overlaps()).isEqualTo(overlaps);

		// Every evening slot of the two weeks is in use, by us or by what was there before
		assertThat(count("""
				SELECT count(*) FROM generate_series(1, 13) d CROSS JOIN halls h WHERE NOT EXISTS (
				    SELECT 1 FROM showtimes s JOIN movies m ON m.id = s.movie_id WHERE s.hall_id = h.id
				    AND s.starts_at < (CURRENT_DATE + d + TIME '23:59') AT TIME ZONE 'Africa/Tunis'
				    AND s.starts_at + m.duration_minutes * INTERVAL '1 minute' > (CURRENT_DATE + d + TIME '21:00') AT TIME ZONE 'Africa/Tunis')
				""")).isZero();
		assertThat(count("SELECT count(*) FROM events WHERE starts_at BETWEEN now() AND now() + INTERVAL '14 days'")).isGreaterThanOrEqualTo(5);
	}

	@Test
	void theDemoCustomerHasSomethingOnEveryPage() {
		startWithoutDemoCustomer();
		seed();
		assertThat(passwords.matches(PASSWORD, db.sql("SELECT password_hash FROM users WHERE email = ?").param(DemoSeed.EMAIL)
			.query(String.class).single())).isTrue();
		assertThat(count("SELECT count(*) FROM bookings WHERE status = 'PAID' AND" + USER)).isEqualTo(9);
		assertThat(count("SELECT sum(floor(total)) FROM bookings WHERE" + USER)).isGreaterThanOrEqualTo(100);
		assertThat(count("SELECT count(*) FROM film_notes WHERE on_watchlist AND" + USER)).isEqualTo(3);
		assertThat(count("SELECT count(*) FROM hall_requests WHERE status = 'PENDING' AND" + USER)).isEqualTo(1);
		// The total is what the seats and snacks add up to
		assertThat(count("""
				SELECT count(*) FROM bookings b WHERE b.total <> (SELECT sum(price) FROM booking_seats WHERE booking_id = b.id)
				    + coalesce((SELECT sum(price * quantity) FROM booking_snacks WHERE booking_id = b.id), 0) AND""" + USER)).isZero();
	}

	@Test
	void needsAPassword() {
		assertThatIllegalStateException().isThrownBy(() -> new DemoSeed(db, passwords, "").run(null));
	}

	private void seed() {
		new DemoSeed(db, passwords, PASSWORD).run(null);
	}

	/** The dev database may have been seeded already. */
	private void startWithoutDemoCustomer() {
		for (String table : List.of("bookings", "hall_requests", "reviews", "waitlist")) {
			db.sql("DELETE FROM " + table + " WHERE" + USER).update();
		}
		db.sql("DELETE FROM users WHERE email = ?").param(DemoSeed.EMAIL).update();
	}

	private List<Long> counts() {
		return List.of("showtimes", "events", "movies", "users", "bookings", "booking_seats", "booking_snacks", "film_notes", "hall_requests")
			.stream().map(table -> count("SELECT count(*) FROM " + table)).toList();
	}

	private long overlaps() {
		return count("""
				SELECT count(*) FROM showtimes a JOIN movies ma ON ma.id = a.movie_id
				JOIN showtimes b ON b.hall_id = a.hall_id AND b.id <> a.id JOIN movies mb ON mb.id = b.movie_id
				WHERE a.starts_at < b.starts_at + mb.duration_minutes * INTERVAL '1 minute'
				  AND b.starts_at < a.starts_at + ma.duration_minutes * INTERVAL '1 minute'
				""");
	}

	private long count(String sql) {
		return db.sql(sql).query(Long.class).single();
	}

}
