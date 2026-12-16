package com.cinema.booking;

import java.util.List;

import com.cinema.auth.AccountDeleted;
import com.cinema.mail.RecordingMailSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WaitlistTests extends BookingTestBase {

	private static final String SUBJECT = "A seat is free: hold-test";

	@Autowired WaitlistService waitlist;
	@Autowired RecordingMailSender mail;
	@Autowired ApplicationEventPublisher events;

	/** Has every seat: one booking for each, so that a test can free them one by one. */
	long owner;
	List<Long> sold;
	/** Waiting in this order. */
	List<Long> queue;

	@BeforeEach
	void sellOut() {
		mail.clear();
		owner = insertUser("owner");
		sold = seats.stream().map(seat -> {
			long id = insert("INSERT INTO bookings (user_id, showtime_id, status, total) VALUES (%d, %d, 'PAID', 10)".formatted(owner, showtime));
			db.sql("INSERT INTO booking_seats (booking_id, showtime_id, seat_id, price) VALUES (?, ?, ?, 10)").params(id, showtime, seat).update();
			return id;
		}).toList();
		// Not in the order of their ids
		long third = insertUser("third");
		queue = List.of(bob, alice, third);
	}

	@AfterEach
	void deleteUsers() {
		db.sql("DELETE FROM waitlist WHERE showtime_id = ?").param(showtime).update();
		db.sql("DELETE FROM bookings WHERE showtime_id = ?").param(showtime).update();
		db.sql("DELETE FROM users WHERE email LIKE 'wait-%@test.local'").update();
	}

	@Test
	void onlyForAFutureShowingWithoutFreeSeats() throws Exception {
		mvc.perform(post(url())).andExpect(status().isUnauthorized());
		free(0);
		join(alice).andExpect(status().isConflict());

		// Someone else's hold counts as taken, until it expires
		long held = bookingId(hold(bob, seats.get(0)).andExpect(status().isCreated()));
		join(alice).andExpect(status().isNoContent());
		leave(alice);
		expire(held);
		join(alice).andExpect(status().isConflict());

		hold(bob, seats.get(0)).andExpect(status().isCreated());
		db.sql("UPDATE showtimes SET starts_at = now() - interval '1 minute' WHERE id = ?").param(showtime).update();
		join(alice).andExpect(status().isConflict());
		mvc.perform(post("/api/showtimes/" + Long.MAX_VALUE + "/waitlist").with(user(alice))).andExpect(status().isNotFound());
	}

	@Test
	void everyoneHasOnePlaceAndCanLeave() throws Exception {
		everyoneJoins();
		join(bob).andExpect(status().isNoContent()); // keeps the place
		place(bob).andExpect(jsonPath("$[0].position").value(1));
		place(queue.get(2)).andExpect(jsonPath("$[0].position").value(3));
		leave(alice);
		place(alice).andExpect(jsonPath("$", hasSize(0)));
		place(queue.get(2)).andExpect(jsonPath("$[0].position").value(2));
	}

	@Test
	void nobodyIsToldWhileItIsFull() throws Exception {
		everyoneJoins();
		waitlist.tellNext();
		assertThat(told()).isEmpty();
	}

	@Test
	void oneFreeSeatGoesToTheFirstAndTheNextWaitsForTheirTurn() throws Exception {
		everyoneJoins();
		free(0);
		waitlist.tellNext();
		waitlist.tellNext();
		assertThat(told()).containsExactly(bob);
		assertThat(mail.await("hold-bob@test.local", SUBJECT, "").text()).contains("/movies/" + movie + "/showtimes/" + showtime);
		mail.assertCount(1, "hold-bob@test.local", SUBJECT, "");
		mail.assertCount(0, "hold-alice@test.local", SUBJECT, "");
		place(bob).andExpect(jsonPath("$[0].position").value(nullValue()));

		// Bob takes the seat: nothing is left for Alice until another one is free
		hold(bob, seats.get(0)).andExpect(status().isCreated());
		waitlist.tellNext();
		assertThat(told()).containsExactly(bob);
		free(5);
		waitlist.tellNext();
		assertThat(told()).containsExactly(bob, alice);
	}

	@Test
	void theNextIsToldWhenTheFirstDoesNothing() throws Exception {
		everyoneJoins();
		free(0);
		waitlist.tellNext();
		db.sql("UPDATE waitlist SET notified_at = now() - interval '14 minutes' WHERE user_id = ?").param(bob).update();
		waitlist.tellNext();
		assertThat(told()).containsExactly(bob);
		db.sql("UPDATE waitlist SET notified_at = now() - interval '16 minutes' WHERE user_id = ?").param(bob).update();
		waitlist.tellNext();
		assertThat(told()).containsExactly(bob, alice);
	}

	@Test
	void twoFreeSeatsTellTwoInOrder() throws Exception {
		everyoneJoins();
		free(0);
		free(1);
		waitlist.tellNext();
		assertThat(told()).containsExactly(bob, alice);
		mail.await("hold-alice@test.local", SUBJECT, "");
		assertThat(mail.recipients(SUBJECT)).containsExactly("hold-bob@test.local", "hold-alice@test.local");
	}

	@Test
	void anExpiredHoldCountsAsFreeAndStartedFilmsAreSkipped() throws Exception {
		everyoneJoins();
		db.sql("UPDATE bookings SET status = 'HELD', hold_expires_at = now() - interval '1 second' WHERE id = ?").param(sold.get(0)).update();
		db.sql("UPDATE showtimes SET starts_at = now() - interval '1 minute' WHERE id = ?").param(showtime).update();
		waitlist.tellNext();
		assertThat(told()).isEmpty();
		db.sql("UPDATE showtimes SET starts_at = now() + interval '1 day' WHERE id = ?").param(showtime).update();
		waitlist.tellNext();
		assertThat(told()).containsExactly(bob);
	}

	@Test
	void joiningAgainAfterAnEmailStartsAtTheEnd() throws Exception {
		everyoneJoins();
		free(0);
		waitlist.tellNext();
		hold(alice, seats.get(0)).andExpect(status().isCreated());
		join(bob).andExpect(status().isNoContent());
		place(bob).andExpect(jsonPath("$[0].position").value(3));
	}

	@Test
	void deletingAnAccountLeavesTheQueue() throws Exception {
		everyoneJoins();
		events.publishEvent(new AccountDeleted(bob));
		place(alice).andExpect(jsonPath("$[0].position").value(1));
	}

	private void everyoneJoins() throws Exception {
		for (long user : queue) {
			join(user).andExpect(status().isNoContent());
		}
	}

	private void free(int index) {
		db.sql("DELETE FROM bookings WHERE id = ?").param(sold.get(index)).update();
	}

	private List<Long> told() {
		return db.sql("SELECT user_id FROM waitlist WHERE showtime_id = ? AND notified_at IS NOT NULL ORDER BY id").param(showtime)
			.query(Long.class).list();
	}

	private long insertUser(String name) {
		return insert("INSERT INTO users (email, password_hash, role, email_verified) VALUES ('wait-%s@test.local', 'x', 'CUSTOMER', TRUE)".formatted(name));
	}

	private String url() {
		return "/api/showtimes/" + showtime + "/waitlist";
	}

	private ResultActions join(long user) throws Exception {
		return mvc.perform(post(url()).with(user(user)));
	}

	private void leave(long user) throws Exception {
		mvc.perform(delete(url()).with(user(user))).andExpect(status().isNoContent());
	}

	private ResultActions place(long user) throws Exception {
		return mvc.perform(get("/api/me/waitlist").with(user(user))).andExpect(status().isOk());
	}

}
