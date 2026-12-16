package com.cinema.booking;

import com.cinema.auth.AccountDeleted;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReviewTests extends BookingTestBase {

	@Autowired ApplicationEventPublisher events;

	@Test
	void onlyAPaidBookingForAShowingThatHasEndedCounts() throws Exception {
		mvc.perform(post("/api/movies/" + movie + "/reviews").contentType(MediaType.APPLICATION_JSON).content(body(5, "Great")))
			.andExpect(status().isUnauthorized());
		showingStartedMinutesAgo(200);
		write(alice, 5, "Great").andExpect(status().isForbidden());

		long id = insertBooking(alice, "CANCELLED");
		for (String state : new String[] { "CANCELLED", "REFUNDED", "HELD" }) {
			db.sql("UPDATE bookings SET status = ? WHERE id = ?").params(state, id).update();
			write(alice, 5, "Great").andExpect(status().isForbidden());
		}
		db.sql("UPDATE bookings SET status = 'PAID' WHERE id = ?").param(id).update();

		// The film lasts 90 minutes
		showingStartedMinutesAgo(89);
		write(alice, 5, "Great").andExpect(status().isForbidden());
		mine(alice).andExpect(jsonPath("$.allowed").value(false));
		showingStartedMinutesAgo(91);
		mine(alice).andExpect(jsonPath("$.allowed").value(true)).andExpect(jsonPath("$.review").value(nullValue()));
		write(bob, 5, "Great").andExpect(status().isForbidden());
		write(alice, 5, "Great").andExpect(status().isCreated());
	}

	@Test
	void onePerUserAndFilmWithStarsAndText() throws Exception {
		bothHaveSeenIt();
		write(alice, 0, "x").andExpect(status().isBadRequest());
		write(alice, 6, "x").andExpect(status().isBadRequest());
		write(alice, 3, " ").andExpect(status().isBadRequest());
		write(alice, 3, "x".repeat(2001)).andExpect(status().isBadRequest());
		write(alice, 3, "Fine").andExpect(status().isCreated());
		write(alice, 5, "Better the second time").andExpect(status().isConflict());
		write(bob, 4, "Good").andExpect(status().isCreated());

		db.sql("UPDATE users SET name = 'Bob Secret' WHERE id = ?").param(bob).update();
		film().andExpect(jsonPath("$.average").value(3.5)).andExpect(jsonPath("$.count").value(2))
			.andExpect(jsonPath("$.reviews[0].author").value("Bob")).andExpect(jsonPath("$.reviews[1].author").value(nullValue()))
			.andExpect(jsonPath("$.reviews[0].email").doesNotExist());
	}

	@Test
	void hiddenReviewsDisappearAndDontCount() throws Exception {
		bothHaveSeenIt();
		write(alice, 1, "Rude");
		write(bob, 5, "Good");
		long id = db.sql("SELECT id FROM reviews WHERE user_id = ?").param(alice).query(Long.class).single();
		hide(id, true, "CUSTOMER").andExpect(status().isForbidden());
		mvc.perform(get("/api/admin/reviews").with(user(alice))).andExpect(status().isForbidden());

		hide(id, true, "ADMIN").andExpect(status().isNoContent());
		film().andExpect(jsonPath("$.average").value(5.0)).andExpect(jsonPath("$.count").value(1)).andExpect(jsonPath("$.reviews", hasSize(1)));
		mine(alice).andExpect(jsonPath("$.review.hidden").value(true));
		write(alice, 5, "Again").andExpect(status().isConflict());

		hide(id, false, "ADMIN").andExpect(status().isNoContent());
		film().andExpect(jsonPath("$.count").value(2));
	}

	@Test
	void deletingAnAccountDeletesItsReviews() throws Exception {
		bothHaveSeenIt();
		write(alice, 4, "Mine");
		write(bob, 5, "Good");
		events.publishEvent(new AccountDeleted(alice));
		assertThat(db.sql("SELECT user_id FROM reviews WHERE movie_id = ?").param(movie).query(Long.class).list()).containsExactly(bob);
	}

	private void bothHaveSeenIt() {
		insertBooking(alice, "PAID");
		insertBooking(bob, "PAID");
		showingStartedMinutesAgo(91);
	}

	private long insertBooking(long user, String state) {
		return insert("INSERT INTO bookings (user_id, showtime_id, status, hold_expires_at, total) VALUES (%d, %d, '%s', now() + interval '5 minutes', 10)"
			.formatted(user, showtime, state));
	}

	private void showingStartedMinutesAgo(int minutes) {
		db.sql("UPDATE showtimes SET starts_at = now() - ? * interval '1 minute' WHERE id = ?").params(minutes, showtime).update();
	}

	private static String body(int stars, String text) {
		return "{\"stars\":%d,\"text\":\"%s\"}".formatted(stars, text);
	}

	private ResultActions write(long user, int stars, String text) throws Exception {
		return mvc.perform(post("/api/movies/" + movie + "/reviews").with(user(user)).contentType(MediaType.APPLICATION_JSON).content(body(stars, text)));
	}

	private ResultActions mine(long user) throws Exception {
		return mvc.perform(get("/api/me/movies/" + movie + "/review").with(user(user))).andExpect(status().isOk());
	}

	private ResultActions film() throws Exception {
		return mvc.perform(get("/api/movies/" + movie + "/reviews")).andExpect(status().isOk());
	}

	private ResultActions hide(long id, boolean hidden, String role) throws Exception {
		return mvc.perform(put("/api/admin/reviews/" + id + "/hidden").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role)))
			.contentType(MediaType.APPLICATION_JSON).content("{\"hidden\":" + hidden + "}"));
	}

}
