package com.cinema.booking;

import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import javax.imageio.ImageIO;

import com.cinema.booking.StripeGateway.CheckoutSession;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.stripe.net.Webhook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Stripe's API is mocked; webhook signatures are real. */
class PaymentTests extends BookingTestBase {

	private static final String COMPLETED = "checkout.session.completed";
	private static final String EXPIRED = "checkout.session.expired";

	@MockitoBean StripeGateway stripe;
	@Value("${app.stripe-webhook-secret}") String webhookSecret;

	long booking;
	String session;

	@BeforeEach
	void aliceHoldsTwoSeats() throws Exception {
		booking = bookingId(hold(alice, seats.get(0), seats.get(1)).andExpect(status().isCreated()));
		session = "cs_test_" + booking;
		when(stripe.createSession(any(), any(), any(), any())).thenReturn(new CheckoutSession(session, "https://pay.test/1"));
	}

	@Test
	void checkoutExtendsTheHoldAndChargesServerPrices() throws Exception {
		Instant before = Instant.now();
		checkout(alice).andExpect(status().isOk()).andExpect(jsonPath("$.url").value("https://pay.test/1"));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<BookingRepository.SeatRow>> lines = ArgumentCaptor.forClass(List.class);
		var sessionEnd = ArgumentCaptor.forClass(Instant.class);
		verify(stripe).createSession(eq(booking), eq("hold-test"), lines.capture(), sessionEnd.capture());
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
		verify(stripe, never()).createSession(any(), any(), any(), any());
	}

	@Test
	void secondCheckoutReusesTheOpenSession() throws Exception {
		checkout(alice).andExpect(status().isOk());
		when(stripe.findOpenUrl(booking, session)).thenReturn("https://pay.test/1");
		checkout(alice).andExpect(status().isOk()).andExpect(jsonPath("$.url").value("https://pay.test/1"));
		when(stripe.findOpenUrl(booking, session)).thenReturn(null);
		checkout(alice).andExpect(status().isConflict());
		verify(stripe, times(1)).createSession(any(), any(), any(), any());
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

	private ResultActions checkout(long user) throws Exception {
		return mvc.perform(post("/api/bookings/" + booking + "/checkout").with(user(user)));
	}

	private ResultActions verifyTicket(String token) throws Exception {
		return mvc.perform(post("/api/admin/tickets/verify")
			.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
			.contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + token + "\"}"));
	}

	private String ticketUrl() {
		return "/api/bookings/" + booking + "/ticket";
	}

	private ResultActions webhook(String type) throws Exception {
		return signed(payload(type, booking, session, "paid"));
	}

	private ResultActions signed(String payload) throws Exception {
		return send(payload, signature(payload, webhookSecret, Instant.now().getEpochSecond()));
	}

	private ResultActions send(String payload, String signature) throws Exception {
		return mvc.perform(post("/api/stripe/webhook").contentType(MediaType.APPLICATION_JSON)
			.header("Stripe-Signature", signature).content(payload));
	}

	private static String signature(String payload, String secret, long timestamp) throws Exception {
		return "t=" + timestamp + ",v1=" + Webhook.Util.computeHmacSha256(secret, timestamp + "." + payload);
	}

	/** An old api_version, because a Stripe account's version rarely matches the library's. */
	private static String payload(String type, long bookingId, String session, String paymentStatus) {
		return """
				{"id":"evt_1","object":"event","api_version":"2020-08-27","type":"%s","data":{"object":{
				"id":"%s","object":"checkout.session","payment_intent":"pi_test","payment_status":"%s",
				"metadata":{"booking_id":"%d"}}}}""".formatted(type, session, paymentStatus, bookingId);
	}

	private static String readQr(byte[] png) throws Exception {
		var image = ImageIO.read(new ByteArrayInputStream(png));
		int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
		var source = new RGBLuminanceSource(image.getWidth(), image.getHeight(), pixels);
		return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText();
	}

}
