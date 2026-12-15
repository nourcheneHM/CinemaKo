package com.cinema.booking;

import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Not @Transactional: competing requests need committed data. Creates its own rows and deletes them afterwards. */
@SpringBootTest
@AutoConfigureMockMvc
abstract class BookingTestBase {

	@Autowired MockMvc mvc;
	@Autowired JdbcClient db;

	long alice;
	long bob;
	long hall;
	long movie;
	long showtime;
	/** 12 seats: STANDARD, VIP, unpaired COUPLE, WHEELCHAIR, 6 STANDARD, then a linked COUPLE pair. */
	List<Long> seats;

	@BeforeEach
	void createFixtures() {
		alice = insert("INSERT INTO users (email, password_hash, role) VALUES ('hold-alice@test.local', 'x', 'CUSTOMER')");
		bob = insert("INSERT INTO users (email, password_hash, role) VALUES ('hold-bob@test.local', 'x', 'CUSTOMER')");
		hall = insert("INSERT INTO halls (name) VALUES ('hold-test-hall')");
		movie = insert("INSERT INTO movies (title, description, genre, duration_minutes) VALUES ('hold-test', 'x', 'x', 90)");
		showtime = insert("INSERT INTO showtimes (movie_id, hall_id, starts_at, base_price) VALUES (%d, %d, now() + interval '1 day', 10.01)"
			.formatted(movie, hall));
		db.sql("""
				INSERT INTO seats (hall_id, row_label, number, type, x, y, z)
				SELECT ?, 'A', n, CASE n WHEN 2 THEN 'VIP' WHEN 3 THEN 'COUPLE' WHEN 4 THEN 'WHEELCHAIR' WHEN 11 THEN 'COUPLE' WHEN 12 THEN 'COUPLE' ELSE 'STANDARD' END, n, 0, 5
				FROM generate_series(1, 12) n
				""").param(hall).update();
		seats = db.sql("SELECT id FROM seats WHERE hall_id = ? ORDER BY number").param(hall).query(Long.class).list();
		db.sql("UPDATE seats SET pair_id = ? WHERE id = ?").params(seats.get(11), seats.get(10)).update();
		db.sql("UPDATE seats SET pair_id = ? WHERE id = ?").params(seats.get(10), seats.get(11)).update();
	}

	@AfterEach
	void deleteFixtures() {
		db.sql("DELETE FROM bookings WHERE showtime_id = ?").param(showtime).update();
		db.sql("DELETE FROM showtimes WHERE id = ?").param(showtime).update();
		db.sql("DELETE FROM seats WHERE hall_id = ?").param(hall).update();
		db.sql("DELETE FROM halls WHERE id = ?").param(hall).update();
		db.sql("DELETE FROM movies WHERE id = ?").param(movie).update();
		db.sql("DELETE FROM users WHERE id IN (?, ?)").params(alice, bob).update();
	}

	long insert(String sql) {
		return db.sql(sql + " RETURNING id").query(Long.class).single();
	}

	void expire(long booking) {
		db.sql("UPDATE bookings SET hold_expires_at = now() - interval '1 second' WHERE id = ?").param(booking).update();
	}

	String bookingStatus(long booking) {
		return db.sql("SELECT status FROM bookings WHERE id = ?").param(booking).query(String.class).single();
	}

	String seatStatus(int index) throws Exception {
		String json = mvc.perform(get("/api/showtimes/" + showtime + "/seats")).andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		return JsonPath.read(json, "$[" + index + "].status");
	}

	ResultActions hold(long user, Long... seatIds) throws Exception {
		return hold(user, "{\"seatIds\":%s}".formatted(List.of(seatIds)));
	}

	ResultActions hold(long user, String body) throws Exception {
		return mvc.perform(post("/api/showtimes/" + showtime + "/holds").with(user(user))
			.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	static RequestPostProcessor user(long id) {
		return jwt().jwt(token -> token.subject(String.valueOf(id)));
	}

	static long bookingId(ResultActions result) throws Exception {
		return JsonPath.<Integer>read(result.andReturn().getResponse().getContentAsString(), "$.bookingId");
	}

}
