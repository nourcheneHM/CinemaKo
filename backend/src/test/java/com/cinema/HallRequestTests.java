package com.cinema;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HallRequestTests {

	// Far away from anything in the development database
	private static final Instant MONDAY = Instant.parse("2035-01-01T00:00:00Z");

	@Autowired MockMvc mvc;
	@Autowired JdbcClient db;

	long alice;
	long bob;
	long hall;

	@BeforeEach
	void createFixtures() {
		alice = insert("INSERT INTO users (email, password_hash, role, name) VALUES ('hire-alice@test.local', 'x', 'CUSTOMER', 'Alice A')");
		bob = insert("INSERT INTO users (email, password_hash, role) VALUES ('hire-bob@test.local', 'x', 'CUSTOMER')");
		hall = insert("INSERT INTO halls (name) VALUES ('hire-test-hall')");
	}

	@Test
	void customersSeeTheirOwnRequestsWithTheNote() throws Exception {
		long id = request(alice, "PENDING", at(10), at(13));
		admin(id, "reject", "{\"note\":\"  We are closed  \"}").andExpect(status().isNoContent());
		mvc.perform(get("/api/me/hall-requests").with(user(alice))).andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].status").value("REJECTED")).andExpect(jsonPath("$[0].adminNote").value("We are closed"))
			.andExpect(jsonPath("$[0].hallName").value("hire-test-hall"));
		mvc.perform(get("/api/me/hall-requests").with(user(bob))).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/api/me/hall-requests")).andExpect(status().isUnauthorized());
		admin(request(alice, "PENDING", at(10), at(13)), "approve", "{\"note\":\"" + "x".repeat(1001) + "\"}").andExpect(status().isBadRequest());
	}

	@Test
	void customersCancelWhilePendingOrBeforeTheDate() throws Exception {
		Instant past = Instant.now().minus(1, ChronoUnit.HOURS);
		long pending = request(alice, "PENDING", at(10), at(13));
		cancel(pending, bob).andExpect(status().isNotFound());
		mvc.perform(post("/api/hall-requests/" + pending + "/cancel")).andExpect(status().isUnauthorized());
		assertThat(requestStatus(pending)).isEqualTo("PENDING");
		cancel(pending, alice).andExpect(status().isNoContent());
		assertThat(requestStatus(pending)).isEqualTo("CANCELLED");
		cancel(pending, alice).andExpect(status().isConflict());
		admin(pending, "approve", "").andExpect(status().isConflict());

		cancel(request(alice, "APPROVED", at(10), at(13)), alice).andExpect(status().isNoContent());
		cancel(request(alice, "PENDING", past, at(13)), alice).andExpect(status().isNoContent());
		cancel(request(alice, "REJECTED", at(10), at(13)), alice).andExpect(status().isConflict());
		cancel(request(alice, "APPROVED", past, at(13)), alice).andExpect(status().isConflict());
	}

	@Test
	void adminCancelsAnApprovedHireAndTheHallIsFree() throws Exception {
		long hire = request(alice, "APPROVED", at(10), at(13));
		long other = request(bob, "PENDING", at(12), at(15));
		admin(other, "approve", "").andExpect(status().isConflict());
		// Undo the refused approval, which the test's own transaction would otherwise keep
		db.sql("UPDATE hall_requests SET status = 'PENDING' WHERE id = ?").param(other).update();

		admin(other, "cancel", "").andExpect(status().isConflict()); // not approved
		admin(hire, "cancel", "{\"note\":\"Broken projector\"}").andExpect(status().isNoContent());
		admin(hire, "cancel", "").andExpect(status().isConflict());
		admin(0, "cancel", "").andExpect(status().isNotFound());
		admin(other, "approve", "").andExpect(status().isNoContent());
		mvc.perform(get("/api/me/hall-requests").with(user(alice))).andExpect(jsonPath("$[0].status").value("CANCELLED"))
			.andExpect(jsonPath("$[0].adminNote").value("Broken projector"));
		admin(request(alice, "APPROVED", Instant.now().minusSeconds(60), at(1)), "cancel", "").andExpect(status().isConflict());
	}

	@Test
	void theScheduleHasEverythingThatTouchesTheWeek() throws Exception {
		long film = insert("INSERT INTO movies (title, description, genre, duration_minutes) VALUES ('Film', 'x', 'x', 120)");
		long event = insert("INSERT INTO events (title, description, starts_at) VALUES ('Quiz', 'x', now())");
		long eventFilm = insert("INSERT INTO movies (title, description, genre, duration_minutes, event_id) VALUES ('Quiz', 'x', 'x', 60, " + event + ")");
		long seat = insert("INSERT INTO seats (hall_id, row_label, number, type, x, y, z) VALUES (" + hall + ", 'A', 1, 'STANDARD', 0, 0, 5)");
		showtime(film, at(-2)); // ends as the week starts
		showtime(film, at(-1)); // runs into the week
		long showing = showtime(film, at(20));
		showtime(eventFilm, at(30));
		showtime(film, at(7 * 24)); // next week
		long booking = insert("INSERT INTO bookings (user_id, showtime_id, status, total) VALUES (" + alice + ", " + showing + ", 'PAID', 10)");
		db.sql("INSERT INTO booking_seats VALUES (?, ?, ?, 10)").params(booking, showing, seat).update();
		long hire = request(alice, "APPROVED", at(40), at(44));
		request(alice, "PENDING", at(50), at(54));
		request(alice, "CANCELLED", at(60), at(64));

		String mine = "$[?(@.hallId == " + hall + ")]";
		schedule("ADMIN").andExpect(status().isOk()).andExpect(jsonPath(mine, hasSize(4)))
			.andExpect(jsonPath(mine + ".kind").value(org.hamcrest.Matchers.contains("SHOWTIME", "SHOWTIME", "EVENT", "PRIVATE")))
			.andExpect(jsonPath("$[?(@.id == " + showing + " && @.kind == 'SHOWTIME')].endsAt").value(at(22).toString()))
			.andExpect(jsonPath("$[?(@.id == " + showing + " && @.kind == 'SHOWTIME')].soldSeats").value(1))
			.andExpect(jsonPath("$[?(@.id == " + hire + " && @.kind == 'PRIVATE')].request.name").value("Alice A"));
		schedule("CUSTOMER").andExpect(status().isForbidden());
	}

	@Test
	void everyoneSeesThatAHallIsPrivateButNotForWhom() throws Exception {
		request(alice, "APPROVED", at(40), at(44));
		request(bob, "PENDING", at(50), at(54));
		String json = mvc.perform(get("/api/showtimes/private")).andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.hallName == 'hire-test-hall')]", hasSize(1)))
			.andExpect(jsonPath("$[?(@.hallName == 'hire-test-hall')].startsAt").value(at(40).toString()))
			.andReturn().getResponse().getContentAsString();
		assertThat(json).doesNotContain("Alice", "hire-alice", "message", "guest", "\"id\"");
	}

	private static Instant at(int hours) {
		return MONDAY.plus(hours, ChronoUnit.HOURS);
	}

	private long insert(String sql) {
		return db.sql(sql + " RETURNING id").query(Long.class).single();
	}

	private long request(long user, String status, Instant from, Instant to) {
		return insert("INSERT INTO hall_requests (user_id, hall_id, starts_at, ends_at, guest_count, message, status) VALUES (%d, %d, '%s', '%s', 20, 'secret', '%s')"
			.formatted(user, hall, from, to, status));
	}

	private long showtime(long film, Instant startsAt) {
		return insert("INSERT INTO showtimes (movie_id, hall_id, starts_at, base_price) VALUES (%d, %d, '%s', 10)".formatted(film, hall, startsAt));
	}

	private String requestStatus(long id) {
		return db.sql("SELECT status FROM hall_requests WHERE id = ?").param(id).query(String.class).single();
	}

	private ResultActions cancel(long id, long user) throws Exception {
		return mvc.perform(post("/api/hall-requests/" + id + "/cancel").with(user(user)));
	}

	private ResultActions admin(long id, String action, String body) throws Exception {
		return mvc.perform(post("/api/admin/hall-requests/" + id + "/" + action)
			.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions schedule(String role) throws Exception {
		return mvc.perform(get("/api/admin/schedule").param("from", at(0).toString()).param("to", at(7 * 24).toString())
			.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role))));
	}

	private static RequestPostProcessor user(long id) {
		return jwt().jwt(token -> token.subject(String.valueOf(id)));
	}

}
