package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Stripe's API is mocked; webhook signatures are real. */
class PaymentTests extends BookingTestBase {

	@BeforeEach
	void setUp() throws Exception {
		aliceHoldsTwoSeats();
	}

	@Test
	void checkoutExtendsTheHoldAndChargesServerPrices() throws Exception {
		Instant before = Instant.now();
		checkout(alice).andExpect(status().isOk()).andExpect(jsonPath("$.url").value("https://pay.test/1"));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<BookingRepository.SeatRow>> lines = ArgumentCaptor.forClass(List.class);
		var sessionEnd = ArgumentCaptor.forClass(Instant.class);
		verify(stripe).createSession(eq(booking), eq("hold-test"), lines.capture(), eq(List.of()), eq(new BigDecimal("0.00")), sessionEnd.capture());
		assertThat(lines.getValue()).extracting(line -> line.price().toString()).containsExactly("10.01", "15.02");

		Instant holdEnd = db.sql("SELECT hold_expires_at FROM bookings WHERE id = ?").param(booking)
			.query((row, i) -> row.getTimestamp(1).toInstant()).single();
		assertThat(Duration.between(before, holdEnd)).isCloseTo(Duration.ofMinutes(31), Duration.ofSeconds(10));
		assertThat(sessionEnd.getValue()).isAfter(before.plus(Duration.ofMinutes(30))).isBefore(holdEnd);
	}

	@Test
	void checkoutNeedsTheOwnerAndAnActiveHold() throws Exception {
		mvc.perform(post("/api/bookings/" + booking + "/checkout")).andExpect(status().isUnauthorized());
		checkout(bob).andExpect(status().isNotFound());
		expire(booking);
		checkout(alice).andExpect(status().isConflict());
		verify(stripe, never()).createSession(any(), any(), any(), any(), any(), any());
	}

	@Test
	void secondCheckoutReusesTheOpenSession() throws Exception {
		checkout(alice).andExpect(status().isOk());
		when(stripe.findOpenUrl(booking, session)).thenReturn("https://pay.test/1");
		checkout(alice).andExpect(status().isOk()).andExpect(jsonPath("$.url").value("https://pay.test/1"));
		when(stripe.findOpenUrl(booking, session)).thenReturn(null);
		checkout(alice).andExpect(status().isConflict());
		verify(stripe, times(1)).createSession(any(), any(), any(), any(), any(), any());
	}

	@Test
	void webhookWithoutAValidSignatureIsRejected() throws Exception {
		checkout(alice);
		String payload = payload(COMPLETED, booking, session, "paid");
		long now = Instant.now().getEpochSecond();

		send(payload, signature(payload, "whsec_someoneelsessecret", now)).andExpect(status().isBadRequest());
		send(payload + " ", signature(payload, webhookSecret, now)).andExpect(status().isBadRequest());
		send(payload, signature(payload, webhookSecret, now - 3600)).andExpect(status().isBadRequest());
		send(payload, "nonsense").andExpect(status().isBadRequest());
		mvc.perform(post("/api/stripe/webhook").contentType(MediaType.APPLICATION_JSON).content(payload))
			.andExpect(status().isBadRequest());
		assertThat(bookingStatus(booking)).isEqualTo("HELD");
	}

	@Test
	void duplicatePaymentWebhookChangesNothing() throws Exception {
		checkout(alice);
		webhook(COMPLETED).andExpect(status().isOk());
		webhook(COMPLETED).andExpect(status().isOk());
		webhook(EXPIRED).andExpect(status().isOk());
		assertThat(bookingStatus(booking)).isEqualTo("PAID");
		assertThat(seatStatus(0)).isEqualTo("BOOKED");
		verify(stripe, never()).refund(any(), anyString());
	}

	@Test
	void unpaidUnknownOrMismatchedSessionsAreIgnored() throws Exception {
		checkout(alice);
		signed(payload(COMPLETED, booking, session, "unpaid")).andExpect(status().isOk());
		signed(payload(COMPLETED, booking, "cs_test_other", "paid")).andExpect(status().isOk());
		signed(payload(COMPLETED, Long.MAX_VALUE, session, "paid")).andExpect(status().isOk());
		signed("{\"id\":\"evt_2\",\"object\":\"event\",\"type\":\"customer.created\",\"data\":{\"object\":{\"id\":\"cus_1\",\"object\":\"customer\"}}}")
			.andExpect(status().isOk());
		assertThat(bookingStatus(booking)).isEqualTo("HELD");
	}

	@Test
	void expiredSessionFreesTheSeats() throws Exception {
		checkout(alice);
		webhook(EXPIRED).andExpect(status().isOk());
		assertThat(bookingStatus(booking)).isEqualTo("CANCELLED");
		assertThat(seatStatus(0)).isEqualTo("FREE");
	}

	@Test
	void paymentAfterTheSeatsWereLostIsRefundedOnce() throws Exception {
		checkout(alice);
		expire(booking);
		long bobs = bookingId(hold(bob, seats.get(0)).andExpect(status().isCreated()));

		// Stripe is down for the first attempt: the webhook must fail so that Stripe sends it again
		doThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY)).when(stripe).refund(any(), any());
		webhook(COMPLETED).andExpect(status().isBadGateway());
		assertThat(bookingStatus(booking)).isEqualTo("CANCELLED");

		reset(stripe);
		webhook(COMPLETED).andExpect(status().isOk());
		webhook(COMPLETED).andExpect(status().isOk());
		verify(stripe, times(1)).refund(booking, "pi_test");
		assertThat(bookingStatus(booking)).isEqualTo("REFUNDED");
		assertThat(bookingStatus(bobs)).isEqualTo("HELD");
	}

	@Test
	void ticketIsAcceptedOnlyOnce() throws Exception {
		mvc.perform(get(ticketUrl()).with(user(alice))).andExpect(status().isConflict());
		checkout(alice);
		webhook(COMPLETED);
		mvc.perform(get(ticketUrl()).with(user(bob))).andExpect(status().isNotFound());

		byte[] png = mvc.perform(get(ticketUrl()).with(user(alice))).andExpect(status().isOk())
			.andReturn().getResponse().getContentAsByteArray();
		String token = readQr(png);

		verifyTicket(token).andExpect(status().isOk()).andExpect(jsonPath("$.movieTitle").value("hold-test"))
			.andExpect(jsonPath("$.seats[*].label").value(contains("A1", "A2")));
		verifyTicket(token).andExpect(status().isConflict());
	}

	@Test
	void forgedAndUnpaidTicketsAreRefused() throws Exception {
		checkout(alice);
		webhook(COMPLETED);
		String token = readQr(mvc.perform(get(ticketUrl()).with(user(alice))).andReturn().getResponse().getContentAsByteArray());

		char first = token.charAt(20);
		verifyTicket(token.substring(0, 20) + (first == 'A' ? 'B' : 'A') + token.substring(21)).andExpect(status().isBadRequest());
		verifyTicket(String.valueOf(booking)).andExpect(status().isBadRequest());
		verifyTicket("not base64!").andExpect(status().isBadRequest());

		db.sql("UPDATE bookings SET status = 'REFUNDED' WHERE id = ?").param(booking).update();
		verifyTicket(token).andExpect(status().isConflict());
	}

	@Test
	void historyShowsOnlyMyBookings() throws Exception {
		hold(bob, seats.get(5));
		mvc.perform(get("/api/me/bookings")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/me/bookings").with(user(alice))).andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].id").value(booking)).andExpect(jsonPath("$[0].status").value("HELD"))
			.andExpect(jsonPath("$[0].total").value(25.03))
			.andExpect(jsonPath("$[0].movieId").value(movie)).andExpect(jsonPath("$[0].showtimeId").value(showtime))
			.andExpect(jsonPath("$[0].seats[*].label").value(contains("A1", "A2")));
	}

	private String ticketUrl() {
		return "/api/bookings/" + booking + "/ticket";
	}

}
