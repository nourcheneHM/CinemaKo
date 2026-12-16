package com.cinema.booking;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import com.cinema.auth.User.Language;
import com.cinema.mail.Formats;
import com.cinema.mail.RecordingMailSender;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Goes through the real endpoints and webhooks; only the mail server and Stripe's API are replaced. */
class EmailTests extends BookingTestBase {

	private static final String ALICE = "hold-alice@test.local";
	private static final String HELD = "Your seats are held until";
	private static final String EXPIRED_SUBJECT = "Your hold has expired";
	private static final String FAILED = "Your payment didn't go through";
	private static final String CONFIRMED = "Your booking is confirmed";
	private static final String REFUNDED = "Your payment was refunded";
	private static final String SCANNED = "Your ticket was scanned";

	@Value("${app.frontend-url}") String frontendUrl;
	@Autowired RecordingMailSender mail;
	@Autowired HoldService holds;
	@Autowired TicketTokens tokens;

	@AfterEach
	void deleteOwnRows() {
		db.sql("DELETE FROM hall_requests WHERE hall_id = ?").param(hall).update();
		db.sql("DELETE FROM users WHERE email LIKE 'mail-test-%@test.local'").update();
	}

	@Test
	void registeringSendsAWelcomeEmail() throws Exception {
		register("Mail-Test-1@test.local").andExpect(status().isCreated());
		register("mail-test-1@test.local").andExpect(status().isConflict());

		var welcome = mail.await("mail-test-1@test.local", "Welcome to CinemaKo", "");
		assertThat(welcome.text()).contains("Confirm this address", frontendUrl + "/verify-email#");
		assertThat(welcome.html()).contains("Confirm this address", "color-scheme");
		mail.assertCount(1, "mail-test-1@test.local", "", "");
	}

	@Test
	void holdEmailSaysWhenItExpires() throws Exception {
		aliceHoldsTwoSeats();
		String until = Formats.of(Language.en).time(holdEnd());

		var held = mail.await(ALICE, HELD, ref());
		assertThat(held.subject()).isEqualTo(HELD + " " + until + ": hold-test");
		for (String body : new String[] { held.text(), held.html() }) {
			assertThat(body).contains("Pay before " + until, "A1, A2", "/checkout/" + booking).doesNotContain("null");
		}
	}

	@Test
	void paymentSendsTheTicketAndANumberedInvoiceOnce() throws Exception {
		aliceHoldsTwoSeats();
		checkout(alice);
		webhook(COMPLETED).andExpect(status().isOk());
		webhook(COMPLETED).andExpect(status().isOk());

		var confirmed = mail.await(ALICE, CONFIRMED, ref());
		assertThat(confirmed.html()).contains("cid:qr");
		assertThat(confirmed.inline()).containsOnlyKeys("<qr>");
		assertThat(tokens.verify(readQr(confirmed.inline().get("<qr>")))).contains(booking);

		long number = invoiceNumber(booking);
		String name = "CK-%d-%06d".formatted(Instant.now().atZone(ZoneOffset.UTC).getYear(), number);
		assertThat(confirmed.attachments()).containsOnlyKeys(name + ".pdf", "cinemako-" + booking + ".ics");
		assertThat(new String(confirmed.attachments().get("cinemako-" + booking + ".ics"), StandardCharsets.UTF_8))
			.contains("SUMMARY:hold-test", "Seats: A1\\, A2");
		String invoice = pdfText(confirmed.attachments().get(name + ".pdf"));
		assertThat(invoice).contains(name, ALICE, "hold-test", "A1", "VIP", "TND 10.010", "TND 15.020", "TND 25.030");
		mail.assertCount(1, ALICE, CONFIRMED, ref());

		// The next payment gets the next number
		long first = booking;
		aliceHolds(seats.get(5));
		checkout(alice);
		webhook(COMPLETED).andExpect(status().isOk());
		assertThat(invoiceNumber(booking)).isEqualTo(invoiceNumber(first) + 1);
	}

	@Test
	void declinedCardIsReportedOnceAndTheHoldStays() throws Exception {
		aliceHoldsTwoSeats();
		checkout(alice);
		paymentFails().andExpect(status().isOk());
		paymentFails().andExpect(status().isOk());

		var failed = mail.await(ALICE, FAILED, ref());
		assertThat(failed.text()).contains("still held until " + Formats.of(Language.en).time(holdEnd()), "/checkout/" + booking);
		mail.assertCount(1, ALICE, FAILED, ref());
		assertThat(bookingStatus(booking)).isEqualTo("HELD");

		webhook(COMPLETED);
		mail.await(ALICE, CONFIRMED, ref());
		paymentFails().andExpect(status().isOk());
		mail.assertCount(1, ALICE, FAILED, ref());
	}

	@Test
	void expiryAndLateRefundAreReportedOnce() throws Exception {
		aliceHoldsTwoSeats();
		checkout(alice);
		expire(booking);
		holds.releaseExpired();
		holds.releaseExpired();
		webhook(EXPIRED).andExpect(status().isOk());
		assertThat(bookingStatus(booking)).isEqualTo("CANCELLED");
		assertThat(seatStatus(0)).isEqualTo("FREE");
		assertThat(mail.await(ALICE, EXPIRED_SUBJECT, ref()).text()).contains("/movies/" + movie);
		mail.assertCount(1, ALICE, EXPIRED_SUBJECT, ref());

		webhook(COMPLETED);
		webhook(COMPLETED);
		assertThat(mail.await(ALICE, REFUNDED, ref()).text()).contains("TND\u00a025.030");
		mail.assertCount(1, ALICE, REFUNDED, ref());
	}

	@Test
	void endedStripeSessionSendsTheExpiryEmail() throws Exception {
		aliceHoldsTwoSeats();
		checkout(alice);
		webhook(EXPIRED);
		webhook(EXPIRED);
		mail.await(ALICE, EXPIRED_SUBJECT, ref());
		mail.assertCount(1, ALICE, EXPIRED_SUBJECT, ref());
	}

	@Test
	void releasingAHoldYourselfSendsNothing() throws Exception {
		aliceHoldsTwoSeats();
		mail.await(ALICE, HELD, ref());
		mvc.perform(delete("/api/showtimes/" + showtime + "/holds/" + booking).with(user(alice)))
			.andExpect(status().is2xxSuccessful());
		mail.assertCount(1, ALICE, "", ref());
	}

	@Test
	void scanningATicketSendsOneEmail() throws Exception {
		aliceHoldsTwoSeats();
		checkout(alice);
		webhook(COMPLETED);
		verifyTicket(tokens.create(booking)).andExpect(status().isOk());
		verifyTicket(tokens.create(booking)).andExpect(status().isConflict());
		assertThat(mail.await(ALICE, SCANNED, ref()).text()).contains("can't be used again");
		mail.assertCount(1, ALICE, SCANNED, ref());
	}

	@Test
	void hallRequestsAreAnsweredByEmail() throws Exception {
		long approved = requestHall(3);
		assertThat(mail.await(ALICE, "We received your hall request", "Request: " + approved).text())
			.contains("hold-test-hall", "Guests: 20");
		decide(approved, "approve").andExpect(status().isNoContent());
		mail.await(ALICE, "Your hall request is approved", "Request: " + approved);

		// Rolled back, so the customer must not hear that it was approved
		long overlapping = requestHall(3);
		decide(overlapping, "approve").andExpect(status().isConflict());
		decide(overlapping, "reject").andExpect(status().isNoContent());
		assertThat(mail.await(ALICE, "We can't host your event", "Request: " + overlapping).text()).contains("/private-hire");
		mail.assertCount(0, ALICE, "Your hall request is approved", "Request: " + overlapping);
	}

	@Test
	void theNoteAndCancellationsOfHallRequestsAreEmailed() throws Exception {
		long hire = requestHall(5);
		decide(hire, "approve", "Use the <side> door").andExpect(status().isNoContent());
		var approved = mail.await(ALICE, "Your hall request is approved", "Request: " + hire);
		assertThat(approved.text()).contains("Note from us: Use the <side> door", "/me/hire");
		assertThat(approved.html()).contains("Use the &lt;side&gt; door");
		decide(hire, "cancel", "The projector broke").andExpect(status().isNoContent());
		assertThat(mail.await(ALICE, "We had to cancel your private hire", "Request: " + hire).text()).contains("The projector broke");

		long own = requestHall(5);
		decide(own, "approve", "See you then").andExpect(status().isNoContent());
		mvc.perform(post("/api/hall-requests/" + own + "/cancel").with(user(alice))).andExpect(status().isNoContent());
		assertThat(mail.await(ALICE, "Your hall request is cancelled", "Request: " + own).text()).doesNotContain("See you then");
	}

	@Test
	void requestsDontWaitForASlowMailServerAndAFailedSendIsRetried() throws Exception {
		mail.delayAndFailNext();
		Instant before = Instant.now();
		register("mail-test-2@test.local").andExpect(status().isCreated());
		assertThat(Duration.between(before, Instant.now())).isLessThan(RecordingMailSender.DELAY);
		assertThat(mail.await("mail-test-2@test.local", "Welcome", "")).isNotNull();
		assertThat(mail.failures()).isEqualTo(1);
	}

	private String ref() {
		return "Booking: " + booking + "\n";
	}

	private Instant holdEnd() {
		return db.sql("SELECT hold_expires_at FROM bookings WHERE id = ?").param(booking)
			.query((row, i) -> row.getTimestamp(1).toInstant()).single();
	}

	private long invoiceNumber(long id) {
		return db.sql("SELECT invoice_number FROM bookings WHERE id = ?").param(id).query(Long.class).single();
	}

	private static String pdfText(byte[] pdf) throws Exception {
		try (var reader = new PdfReader(pdf)) {
			return new PdfTextExtractor(reader).getTextFromPage(1).replaceAll("[\\s\\u00a0]+", " ");
		}
	}

	private ResultActions register(String email) throws Exception {
		return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"correct-horse\",\"language\":\"en\"}".formatted(email)));
	}

	private long requestHall(int days) throws Exception {
		Instant from = Instant.now().plus(days, ChronoUnit.DAYS);
		String json = "{\"hallId\":%d,\"startsAt\":\"%s\",\"endsAt\":\"%s\",\"guestCount\":20}"
			.formatted(hall, from, from.plus(3, ChronoUnit.HOURS));
		return JsonPath.<Integer>read(mvc.perform(post("/api/hall-requests").with(user(alice))
			.contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private ResultActions decide(long id, String decision, String note) throws Exception {
		return mvc.perform(post("/api/admin/hall-requests/" + id + "/" + decision)
			.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
			.contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"" + note + "\"}"));
	}

	private ResultActions decide(long id, String decision) throws Exception {
		return mvc.perform(post("/api/admin/hall-requests/" + id + "/" + decision)
			.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))));
	}

}
