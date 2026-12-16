package com.cinema.booking;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HoldTests extends BookingTestBase {

	@Autowired HoldService holds;

	@Test
	void exactlyOneOfTwoConcurrentHoldsWins() throws Exception {
		// 5 rounds, the most one user could win within the 10 seat limit, because one race may happen to run one after the other
		for (int i = 0; i < 10; i += 2) {
			long first = seats.get(i);
			long second = seats.get(i + 1);
			var start = new CyclicBarrier(2);
			try (var threads = Executors.newFixedThreadPool(2)) {
				Callable<Integer> aliceHolds = () -> {
					start.await();
					return hold(alice, first, second).andReturn().getResponse().getStatus();
				};
				// Same seats in the opposite order, which would deadlock if they weren't sorted
				Callable<Integer> bobHolds = () -> {
					start.await();
					return hold(bob, second, first).andReturn().getResponse().getStatus();
				};
				var a = threads.submit(aliceHolds);
				var b = threads.submit(bobHolds);
				assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder(201, 409);
			}
		}
		assertThat(db.sql("SELECT count(*) FROM bookings WHERE showtime_id = ?").param(showtime).query(Integer.class).single())
			.as("the loser leaves no booking behind").isEqualTo(5);
	}

	@Test
	void partlyTakenRequestHoldsNothing() throws Exception {
		hold(alice, seats.get(0)).andExpect(status().isCreated());
		hold(bob, seats.get(0), seats.get(1)).andExpect(status().isConflict());
		assertThat(seatStatus(1)).isEqualTo("FREE");
	}

	@Test
	void holdLastsTenMinutesAndExpiredSeatsCanBeTakenAgain() throws Exception {
		long booking = bookingId(hold(alice, seats.get(0)).andExpect(status().isCreated()));
		assertThat(db.sql("SELECT hold_expires_at BETWEEN now() + interval '9 minutes' AND now() + interval '11 minutes' FROM bookings WHERE id = ?")
			.param(booking).query(Boolean.class).single()).isTrue();
		assertThat(seatStatus(0)).isEqualTo("HELD");

		expire(booking);
		assertThat(seatStatus(0)).isEqualTo("FREE");
		hold(bob, seats.get(0)).andExpect(status().isCreated());
		assertThat(bookingStatus(booking)).isEqualTo("CANCELLED");
	}

	@Test
	void scheduledJobReleasesOnlyExpiredHolds() throws Exception {
		long expired = bookingId(hold(alice, seats.get(0)));
		long active = bookingId(hold(alice, seats.get(1)));
		long paid = bookingId(hold(alice, seats.get(2)));
		db.sql("UPDATE bookings SET status = 'PAID' WHERE id = ?").param(paid).update();
		expire(expired);
		expire(paid);

		holds.releaseExpired();

		assertThat(bookingStatus(expired)).isEqualTo("CANCELLED");
		assertThat(bookingStatus(active)).isEqualTo("HELD");
		assertThat(bookingStatus(paid)).isEqualTo("PAID");
		assertThat(db.sql("SELECT seat_id FROM booking_seats WHERE showtime_id = ?").param(showtime).query(Long.class).list())
			.containsExactlyInAnyOrder(seats.get(1), seats.get(2));
		assertThat(seatStatus(2)).isEqualTo("BOOKED");
	}

	@Test
	void serverComputesPriceFromBasePriceAndSeatType() throws Exception {
		// 10.01 + 15.02 (VIP x1.5) + 12.51 (COUPLE x1.25) + 10.01, each rounded to the cent
		String body = "{\"seatIds\":%s,\"total\":0.01,\"price\":0.01}".formatted(seats.subList(0, 4));
		hold(alice, body).andExpect(status().isCreated()).andExpect(jsonPath("$.total").value(47.55));

		assertThat(db.sql("SELECT price FROM booking_seats WHERE showtime_id = ? ORDER BY seat_id").param(showtime)
			.query(BigDecimal.class).list())
			.containsExactly(new BigDecimal("10.01"), new BigDecimal("15.02"), new BigDecimal("12.51"), new BigDecimal("10.01"));
	}

	@Test
	void onlyTheOwnerCanReleaseAHold() throws Exception {
		long booking = bookingId(hold(alice, seats.get(0)));
		String url = "/api/showtimes/" + showtime + "/holds/" + booking;
		mvc.perform(delete(url)).andExpect(status().isUnauthorized());
		mvc.perform(delete(url).with(user(bob))).andExpect(status().isNotFound());
		assertThat(seatStatus(0)).isEqualTo("HELD");

		mvc.perform(delete(url).with(user(alice))).andExpect(status().isNoContent());
		assertThat(seatStatus(0)).isEqualTo("FREE");
		mvc.perform(delete(url).with(user(alice))).andExpect(status().isNotFound());
	}

	@Test
	void paidBookingCannotBeReleased() throws Exception {
		long booking = bookingId(hold(alice, seats.get(0)));
		db.sql("UPDATE bookings SET status = 'PAID' WHERE id = ?").param(booking).update();
		mvc.perform(delete("/api/showtimes/" + showtime + "/holds/" + booking).with(user(alice)))
			.andExpect(status().isNotFound());
		assertThat(seatStatus(0)).isEqualTo("BOOKED");
	}

	@Test
	void rejectsInvalidHolds() throws Exception {
		hold(alice, "{\"seatIds\":[]}").andExpect(status().isBadRequest());
		hold(alice, "{\"seatIds\":[null]}").andExpect(status().isBadRequest());
		hold(alice, "{\"seatIds\":%s}".formatted(seats.subList(0, 11))).andExpect(status().isBadRequest());
		long otherHallSeat = db.sql("SELECT min(id) FROM seats WHERE hall_id <> ?").param(hall).query(Long.class).single();
		hold(alice, seats.get(0), otherHallSeat).andExpect(status().isBadRequest());
		mvc.perform(post("/api/showtimes/" + showtime + "/holds").contentType(MediaType.APPLICATION_JSON)
			.content("{\"seatIds\":[" + seats.get(0) + "]}")).andExpect(status().isUnauthorized());

		db.sql("UPDATE showtimes SET starts_at = now() - interval '1 minute' WHERE id = ?").param(showtime).update();
		hold(alice, seats.get(0)).andExpect(status().isConflict());
	}

	@Test
	void seatLimitCountsAllBookingsOfAUserForTheShowtime() throws Exception {
		long first = bookingId(hold(alice, seats.subList(0, 6).toArray(Long[]::new)).andExpect(status().isCreated()));
		db.sql("UPDATE bookings SET status = 'PAID' WHERE id = ?").param(first).update();
		hold(alice, seats.get(6), seats.get(7), seats.get(8)).andExpect(status().isCreated());
		hold(alice, seats.get(10), seats.get(11)).andExpect(status().isConflict());
		hold(alice, seats.get(9)).andExpect(status().isCreated());
		hold(bob, seats.get(10), seats.get(11)).andExpect(status().isCreated());
	}

	@Test
	void parallelRequestsCannotPassTheSeatLimit() throws Exception {
		var start = new CyclicBarrier(2);
		try (var threads = Executors.newFixedThreadPool(2)) {
			var a = threads.submit(() -> {
				start.await();
				return hold(alice, seats.subList(0, 6).toArray(Long[]::new)).andReturn().getResponse().getStatus();
			});
			var b = threads.submit(() -> {
				start.await();
				return hold(alice, seats.subList(6, 12).toArray(Long[]::new)).andReturn().getResponse().getStatus();
			});
			assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder(201, 409);
		}
	}

	@Test
	void coupleSeatsAreHeldInPairs() throws Exception {
		hold(alice, seats.get(10)).andExpect(status().isBadRequest());
		hold(alice, seats.get(0), seats.get(11)).andExpect(status().isBadRequest());
		hold(alice, seats.get(10), seats.get(11)).andExpect(status().isCreated());
	}

	/** Each of these sends an email or calls Stripe, and no account has to prove that its address is real. */
	@Test
	void holdsCheckoutsAndHallRequestsAreLimitedPerUser() throws Exception {
		aliceHoldsTwoSeats();
		assertLimited(() -> hold(alice, seats.get(0)));
		assertLimited(() -> checkout(alice));
		assertLimited(() -> mvc.perform(post("/api/hall-requests").with(user(alice)).contentType(MediaType.APPLICATION_JSON).content("""
				{"hallId":0,"startsAt":"2035-01-01T10:00:00Z","endsAt":"2035-01-01T12:00:00Z","guestCount":5}""")));
		hold(bob, seats.get(5)).andExpect(status().isCreated());
	}

	private static void assertLimited(Callable<ResultActions> request) throws Exception {
		boolean limited = false;
		// Up to 21 tries, because a new minute may start in between
		for (int i = 0; i < 21 && !limited; i++) {
			limited = request.call().andReturn().getResponse().getStatus() == 429;
		}
		assertThat(limited).isTrue();
	}

}
