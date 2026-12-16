package com.cinema.booking;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import com.cinema.auth.AccountDeleted;
import com.cinema.mail.Formats;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DiaryTests extends BookingTestBase {

	private static final Instant START = Instant.parse("2031-03-10T18:00:00Z");

	@Autowired ApplicationEventPublisher events;

	@AfterEach
	void deleteOwnRows() {
		db.sql("DELETE FROM hall_requests WHERE hall_id = ?").param(hall).update();
		db.sql("DELETE FROM waitlist WHERE showtime_id = ?").param(showtime).update();
		db.sql("UPDATE movies SET event_id = NULL WHERE id = ?").param(movie).update();
		db.sql("DELETE FROM events WHERE title = 'diary-test'").update();
		db.sql("DELETE FROM bookings WHERE user_id IN (?, ?)").params(alice, bob).update();
		db.sql("DELETE FROM showtimes WHERE movie_id IN (SELECT id FROM movies WHERE title LIKE 'diary-test %')").update();
		db.sql("DELETE FROM movies WHERE title LIKE 'diary-test %'").update();
		db.sql("DELETE FROM halls WHERE name = 'diary-test no seats'").update();
	}

	@Test
	void everythingNeedsALogin() throws Exception {
		mvc.perform(get("/api/me/calendar?from=" + START + "&to=" + START.plusSeconds(1))).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/me/diary")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/me/watchlist")).andExpect(status().isUnauthorized());
		mvc.perform(request(HttpMethod.PUT, "/api/me/watchlist/" + movie)).andExpect(status().isUnauthorized());
	}

	@Test
	void calendarShowsOnlyYourOwnPlans() throws Exception {
		showingStartsAt(START);
		long paid = insertBooking(alice, "PAID");
		db.sql("INSERT INTO booking_seats (booking_id, showtime_id, seat_id, price) VALUES (?, ?, ?, 10), (?, ?, ?, 10)")
			.params(paid, showtime, seats.get(0), paid, showtime, seats.get(1)).update();
		db.sql("INSERT INTO booking_snacks (booking_id, snack_id, name, price, quantity, points) SELECT ?, id, name, price, 1, 0 FROM snacks LIMIT 1")
			.param(paid).update();
		db.sql("UPDATE bookings SET pickup_code = 'DIARY1' WHERE id = ?").param(paid).update();
		long hire = insertHire(alice, "APPROVED", START.plus(1, ChronoUnit.DAYS));
		db.sql("INSERT INTO waitlist (showtime_id, user_id) VALUES (?, ?)").params(showtime, bob).update();

		calendar(alice, START.minusSeconds(60), START.plus(7, ChronoUnit.DAYS))
			.andExpect(jsonPath("$[*].kind", contains("BOOKING", "HIRE")))
			.andExpect(jsonPath("$[*].id", contains((int) paid, (int) hire)))
			.andExpect(jsonPath("$[0].title").value("hold-test")).andExpect(jsonPath("$[0].people").value(2))
			.andExpect(jsonPath("$[0].snacks").value(true)).andExpect(jsonPath("$[0].pickupCode").value("DIARY1"))
			.andExpect(jsonPath("$[0].startsAt").value(START.toString()))
			.andExpect(jsonPath("$[0].endsAt").value(START.plus(90, ChronoUnit.MINUTES).toString()))
			.andExpect(jsonPath("$[1].people").value(40)).andExpect(jsonPath("$[1].title").value(nullValue()));
		calendar(bob, START.minusSeconds(60), START.plus(7, ChronoUnit.DAYS))
			.andExpect(jsonPath("$[*].kind", contains("WAITLIST"))).andExpect(jsonPath("$[0].position").value(1))
			.andExpect(jsonPath("$[0].pickupCode").value(nullValue()));
		// Once they have a seat, the place in the queue is no plan any more
		insertBooking(bob, "PAID");
		calendar(bob, START, START.plusSeconds(1)).andExpect(jsonPath("$[*].kind", contains("BOOKING")));

		long event = insert("INSERT INTO events (title, description, hall_id, starts_at) VALUES ('diary-test', 'x', %d, '%s')".formatted(hall, START));
		db.sql("UPDATE movies SET event_id = ? WHERE id = ?").params(event, movie).update();
		calendar(alice, START, START.plusSeconds(1)).andExpect(jsonPath("$[*].kind", contains("EVENT")));
	}

	// Subscription

	@Test
	void theSubscriptionLinkIsPrivateAndCanBeRevoked() throws Exception {
		Instant start = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
		showingStartsAt(start);
		long paid = insertBooking(alice, "PAID");
		db.sql("UPDATE bookings SET pickup_code = 'DIARY1' WHERE id = ?").param(paid).update();
		insertBooking(alice, "HELD");
		long hire = insertHire(alice, "APPROVED", start.plus(1, ChronoUnit.DAYS));
		insertHire(alice, "PENDING", start.plus(2, ChronoUnit.DAYS));

		mvc.perform(request(HttpMethod.POST, "/api/me/calendar-link")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/me/calendar-link").with(user(alice))).andExpect(jsonPath("$.path").value(nullValue()));
		String path = newLink(alice);
		mvc.perform(get("/api/me/calendar-link").with(user(alice))).andExpect(jsonPath("$.path").value(path));
		mvc.perform(get("/api/me/calendar-link").with(user(bob))).andExpect(jsonPath("$.path").value(nullValue()));

		// No login: calendar apps have none
		String file = mvc.perform(get(path)).andExpect(status().isOk()).andExpect(content().contentType("text/calendar;charset=UTF-8"))
			.andReturn().getResponse().getContentAsString();
		assertThat(file).contains("UID:booking-" + paid + "@cinemako", "SUMMARY:hold-test", "UID:hire-" + hire + "@cinemako", "SUMMARY:Private hire",
				"X-WR-CALNAME:CinemaKo");
		assertThat(file.split("BEGIN:VEVENT")).hasSize(3);
		assertThat(file).doesNotContain("DIARY1", "hold-alice");

		assertThat(mvc.perform(get(newLink(bob))).andReturn().getResponse().getContentAsString()).doesNotContain("VEVENT");
		mvc.perform(get("/api/calendar/" + "x".repeat(43) + ".ics")).andExpect(status().isNotFound());

		String second = newLink(alice);
		mvc.perform(get(path)).andExpect(status().isNotFound());
		mvc.perform(get(second)).andExpect(status().isOk());
		mvc.perform(request(HttpMethod.DELETE, "/api/me/calendar-link").with(user(alice))).andExpect(status().isNoContent());
		mvc.perform(get(second)).andExpect(status().isNotFound());

		String last = newLink(alice);
		events.publishEvent(new AccountDeleted(alice));
		mvc.perform(get(last)).andExpect(status().isNotFound());
	}

	// "You're free"

	@Test
	void suggestionsAreForFreeEveningsInTheGenresWatchedMost() throws Exception {
		mvc.perform(get("/api/me/suggestions")).andExpect(status().isUnauthorized());
		seen("Diary-A", 2);
		seen("Diary-B", 1);
		long onMonday = showing("Diary-B", 1, 20);
		suggestions(bob).andExpect(jsonPath("$", empty())); // nothing watched yet
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) onMonday))).andExpect(jsonPath("$[0].genre").value("Diary-B"));

		long better = showing("Diary-A", 1, 21); // the same evening, a genre she watches more
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) better)));

		showing("Diary-A", 2, 15); // the afternoon
		showing("Diary-C", 2, 22); // a genre she never watched
		showing("Diary-A", 9, 20); // too far away
		long full = showing("Diary-A", 2, 20);
		db.sql("UPDATE showtimes SET hall_id = ? WHERE id = ?").params(insert("INSERT INTO halls (name) VALUES ('diary-test no seats')"), full).update();
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) better)));

		long third = showing("Diary-B", 3, 19);
		long fourth = showing("Diary-A", 4, 19);
		long fifth = showing("Diary-A", 5, 19);
		// At most three, the favourite genre first, and in the order of the days
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) better, (int) fourth, (int) fifth)));

		// A booking that afternoon leaves the evening free, one that runs into it doesn't
		showingStartsAt(local(4, 13));
		long plan = insertBooking(alice, "PAID");
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) better, (int) fourth, (int) fifth)));
		showingStartsAt(local(4, 16));
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) better, (int) third, (int) fifth)));
		db.sql("UPDATE bookings SET status = 'CANCELLED' WHERE id = ?").param(plan).update();
		insertHire(alice, "APPROVED", local(5, 22));
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) better, (int) third, (int) fourth)));
	}

	@Test
	void filmsTheyHaveSeenComeAfterNewOnes() throws Exception {
		seen("Diary-A", 1);
		long seenFilm = db.sql("SELECT s.movie_id FROM bookings b JOIN showtimes s ON s.id = b.showtime_id WHERE b.user_id = ?").param(alice).query(Long.class).single();
		long again = insert("INSERT INTO showtimes (movie_id, hall_id, starts_at, base_price) VALUES (%d, %d, '%s', 10)".formatted(seenFilm, hall, local(1, 18)));
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) again)));
		long fresh = showing("Diary-A", 1, 20);
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) fresh)));
	}

	@Test
	void aFilmIsSuggestedAgainOnlyToFillUpAndNeverWhenTheyHaveATicket() throws Exception {
		seen("Diary-A", 1);
		long first = showing("Diary-A", 1, 20);
		long film = db.sql("SELECT movie_id FROM showtimes WHERE id = ?").param(first).query(Long.class).single();
		String again = "INSERT INTO showtimes (movie_id, hall_id, starts_at, base_price) VALUES (%d, %d, '%s', 10)";
		long second = insert(again.formatted(film, hall, local(2, 20)));
		long third = insert(again.formatted(film, hall, local(3, 20)));
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) first, (int) second, (int) third)));
		long other = showing("Diary-A", 4, 20);
		suggestions(alice).andExpect(jsonPath("$[*].showtimeId", contains((int) first, (int) second, (int) other)));
		db.sql("UPDATE showtimes SET starts_at = starts_at + INTERVAL '20 days' WHERE id = ?").param(other).update();
		insert("INSERT INTO bookings (user_id, showtime_id, status, total) VALUES (%d, %d, 'PAID', 10)".formatted(alice, first));
		suggestions(alice).andExpect(jsonPath("$", empty()));
	}

	private String newLink(long user) throws Exception {
		return JsonPath.read(mvc.perform(request(HttpMethod.POST, "/api/me/calendar-link").with(user(user))).andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString(), "$.path");
	}

	private ResultActions suggestions(long user) throws Exception {
		return mvc.perform(get("/api/me/suggestions").with(user(user))).andExpect(status().isOk());
	}

	/** Alice saw this many films of the genre, long ago. */
	private void seen(String genre, int films) {
		for (int i = 1; i <= films; i++) {
			insert("INSERT INTO bookings (user_id, showtime_id, status, total) VALUES (%d, %d, 'PAID', 10)".formatted(alice, showing(genre, -10 * i, genre.endsWith("A") ? 18 : 20)));
		}
	}

	private long showing(String genre, int days, int hour) {
		long film = insert("INSERT INTO movies (title, description, genre, duration_minutes) VALUES ('diary-test %s', 'x', '%s', 90)".formatted(genre, genre));
		return insert("INSERT INTO showtimes (movie_id, hall_id, starts_at, base_price) VALUES (%d, %d, '%s', 10)".formatted(film, hall, local(days, hour)));
	}

	private static Instant local(int days, int hour) {
		return LocalDate.now(Formats.ZONE).plusDays(days).atTime(hour, 0).atZone(Formats.ZONE).toInstant();
	}

	@Test
	void calendarLeavesOutWhatIsNotCertain() throws Exception {
		showingStartsAt(START);
		for (String state : new String[] { "HELD", "CANCELLED", "REFUNDED" }) {
			insertBooking(alice, state);
		}
		for (String state : new String[] { "PENDING", "REJECTED", "CANCELLED" }) {
			insertHire(alice, state, START);
		}
		calendar(alice, START.minusSeconds(1), START.plusSeconds(1)).andExpect(jsonPath("$", empty()));
	}

	@Test
	void theRangeIncludesItsStartButNotItsEnd() throws Exception {
		showingStartsAt(START);
		insertBooking(alice, "PAID");
		calendar(alice, START, START.plusSeconds(1)).andExpect(jsonPath("$[*].kind", contains("BOOKING")));
		calendar(alice, START.minusSeconds(60), START).andExpect(jsonPath("$", empty()));
		calendar(alice, START.plusSeconds(1), START.plusSeconds(60)).andExpect(jsonPath("$", empty()));

		for (String query : new String[] { "from=" + START + "&to=" + START, "from=" + START + "&to=" + START.minusSeconds(1),
				"from=" + START, "from=monday&to=tuesday", "" }) {
			mvc.perform(get("/api/me/calendar?" + query).with(user(alice))).andExpect(status().isBadRequest());
		}
	}

	@Test
	void watchlistFilmsAppearOnTheirReleaseDayInTunis() throws Exception {
		db.sql("UPDATE movies SET release_date = '2031-03-12' WHERE id = ?").param(movie).update();
		send("PUT", alice, "/watchlist/" + movie, null).andExpect(status().isNoContent());
		send("PUT", alice, "/watchlist/" + movie, null).andExpect(status().isNoContent());
		send("PUT", alice, "/watchlist/999999999", null).andExpect(status().isNotFound());
		send("GET", alice, "/watchlist", null).andExpect(jsonPath("$", contains((int) movie)));
		send("GET", bob, "/watchlist", null).andExpect(jsonPath("$", empty()));

		// Midnight in Tunis is 23:00 in UTC
		Instant day = Instant.parse("2031-03-11T23:00:00Z");
		calendar(alice, day, day.plus(1, ChronoUnit.DAYS)).andExpect(jsonPath("$[*].kind", contains("WATCHLIST")));
		calendar(alice, day.minus(1, ChronoUnit.DAYS), day).andExpect(jsonPath("$", empty()));
		calendar(bob, day, day.plus(1, ChronoUnit.DAYS)).andExpect(jsonPath("$", empty()));

		send("DELETE", alice, "/watchlist/" + movie, null).andExpect(status().isNoContent());
		calendar(alice, day, day.plus(1, ChronoUnit.DAYS)).andExpect(jsonPath("$", empty()));
	}

	@Test
	void diaryHasTheFilmsYouSawWithYourOwnStars() throws Exception {
		insertBooking(alice, "PAID");
		insertBooking(alice, "PAID");
		insertBooking(bob, "REFUNDED");
		// The film lasts 90 minutes
		showingStartsAt(Instant.now().minus(89, ChronoUnit.MINUTES));
		send("GET", alice, "/diary", null).andExpect(jsonPath("$", empty()));
		rate(alice, 4).andExpect(status().isForbidden());

		showingStartsAt(Instant.now().minus(91, ChronoUnit.MINUTES));
		rate(bob, 4).andExpect(status().isForbidden());
		rate(alice, 0).andExpect(status().isBadRequest());
		rate(alice, 6).andExpect(status().isBadRequest());
		send("GET", alice, "/diary", null).andExpect(jsonPath("$[*].title", contains("hold-test"))).andExpect(jsonPath("$[0].stars").value(nullValue()));
		rate(alice, 4).andExpect(status().isNoContent());
		rate(alice, 2).andExpect(status().isNoContent());
		send("GET", alice, "/diary", null).andExpect(jsonPath("$[0].stars").value(2)).andExpect(jsonPath("$[0].snacks").value(false));
		send("GET", bob, "/diary", null).andExpect(jsonPath("$", empty()));
		// It stays private
		mvc.perform(get("/api/movies/" + movie + "/reviews")).andExpect(jsonPath("$.count").value(0));
	}

	@Test
	void deletingAnAccountDeletesItsNotes() throws Exception {
		send("PUT", alice, "/watchlist/" + movie, null);
		send("PUT", bob, "/watchlist/" + movie, null);
		events.publishEvent(new AccountDeleted(alice));
		assertThat(db.sql("SELECT user_id FROM film_notes WHERE movie_id = ?").param(movie).query(Long.class).list()).containsExactly(bob);
	}

	@Test
	void calendarFileOfAnApprovedHire() throws Exception {
		long hire = insertHire(alice, "PENDING", START);
		String path = "/api/hall-requests/" + hire + "/calendar";
		mvc.perform(get(path)).andExpect(status().isUnauthorized());
		mvc.perform(get(path).with(user(bob))).andExpect(status().isNotFound());
		mvc.perform(get(path).with(user(alice))).andExpect(status().isConflict());
		db.sql("UPDATE hall_requests SET status = 'APPROVED' WHERE id = ?").param(hire).update();
		mvc.perform(get(path).with(user(alice))).andExpect(status().isOk())
			.andExpect(content().string(containsString("UID:hire-" + hire + "@"))).andExpect(content().string(containsString("DTSTART:20310310T180000Z")));
	}

	private ResultActions calendar(long user, Instant from, Instant to) throws Exception {
		return mvc.perform(get("/api/me/calendar?from=" + from + "&to=" + to).with(user(user))).andExpect(status().isOk());
	}

	private ResultActions send(String method, long user, String path, String body) throws Exception {
		var request = request(HttpMethod.valueOf(method), "/api/me" + path).with(user(user));
		return mvc.perform(body == null ? request : request.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions rate(long user, int stars) throws Exception {
		return send("PUT", user, "/diary/" + movie + "/rating", "{\"stars\":" + stars + "}");
	}

	private void showingStartsAt(Instant time) {
		db.sql("UPDATE showtimes SET starts_at = CAST(? AS TIMESTAMPTZ) WHERE id = ?").params(time.toString(), showtime).update();
	}

	private long insertBooking(long user, String state) {
		return insert("INSERT INTO bookings (user_id, showtime_id, status, hold_expires_at, total) VALUES (%d, %d, '%s', now() + interval '5 minutes', 10)"
			.formatted(user, showtime, state));
	}

	private long insertHire(long user, String state, Instant start) {
		return insert("INSERT INTO hall_requests (user_id, hall_id, starts_at, ends_at, guest_count, status) VALUES (%d, %d, '%s', '%s', 40, '%s')"
			.formatted(user, hall, start, start.plus(3, ChronoUnit.HOURS), state));
	}

}
