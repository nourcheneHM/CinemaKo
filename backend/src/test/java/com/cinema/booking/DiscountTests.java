package com.cinema.booking;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import com.cinema.auth.AccountDeleted;
import com.cinema.booking.StripeGateway.CheckoutSession;
import com.cinema.mail.RecordingMailSender;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Promo codes and gift cards. */
class DiscountTests extends BookingTestBase {

	private static final String ALICE = "hold-alice@test.local";
	private static final String FRIEND = "gift-friend@test.local";

	@Autowired RecordingMailSender mail;
	@Autowired HoldService holds;
	@Autowired ApplicationEventPublisher events;

	@BeforeEach
	void holdSeats() throws Exception {
		mail.clear();
		aliceHoldsTwoSeats(); // 10.01 + 15.02 = 25.03
	}

	@AfterEach
	void deleteCodes() {
		db.sql("DELETE FROM bookings WHERE showtime_id = ?").param(showtime).update();
		db.sql("DELETE FROM promo_codes WHERE code LIKE 'TEST-%'").update();
		db.sql("DELETE FROM snacks WHERE name LIKE 'test %'").update();
	}

	// Promo codes

	@Test
	void onlyAdminsManageCodesAndTheInputIsChecked() throws Exception {
		String valid = "{\"code\":\"test-ten\",\"percent\":10,\"expiresOn\":\"2099-01-31\",\"maxUses\":5}";
		send("POST", "/api/admin/promo-codes", valid, user(alice)).andExpect(status().isForbidden());
		send("GET", "/api/admin/promo-codes", "", user(alice)).andExpect(status().isForbidden());
		for (String invalid : List.of("{\"code\":\"TEST-X\"}", "{\"code\":\"TEST-X\",\"percent\":10,\"amount\":5}",
				"{\"code\":\"TEST-X\",\"percent\":101}", "{\"code\":\"TEST-X\",\"percent\":0}", "{\"code\":\"TEST-X\",\"amount\":-1}",
				"{\"code\":\"TEST X\",\"percent\":10}", "{\"percent\":10}", "{\"code\":\"TEST-X\",\"percent\":10,\"maxUses\":0}")) {
			send("POST", "/api/admin/promo-codes", invalid, admin()).andExpect(status().isBadRequest());
		}
		int id = JsonPath.read(send("POST", "/api/admin/promo-codes", valid, admin()).andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value("TEST-TEN")).andExpect(jsonPath("$.uses").value(0))
			.andReturn().getResponse().getContentAsString(), "$.id");
		send("POST", "/api/admin/promo-codes", valid, admin()).andExpect(status().isConflict());

		apply(alice, "TEST-TEN").andExpect(status().isOk());
		send("GET", "/api/admin/promo-codes", "", admin()).andExpect(jsonPath("$[?(@.id == " + id + ")].uses").value(1));
		send("PUT", "/api/admin/promo-codes/" + id, "{\"code\":\"TEST-FIVE\",\"amount\":5}", admin()).andExpect(status().isOk())
			.andExpect(jsonPath("$.percent").isEmpty()).andExpect(jsonPath("$.maxUses").isEmpty());
		send("DELETE", "/api/admin/promo-codes/" + id, "", admin()).andExpect(status().isNoContent());
		send("DELETE", "/api/admin/promo-codes/" + id, "", admin()).andExpect(status().isNotFound());
		send("PUT", "/api/admin/promo-codes/" + id, valid, admin()).andExpect(status().isNotFound());
	}

	@ParameterizedTest
	@CsvSource({ "percent, 10, 2.50, 22.53", "percent, 50, 12.52, 12.51", "amount, 5, 5.00, 20.03",
			"percent, 100, 25.03, 0", "amount, 900, 25.03, 0",
			// 0.03 would be left, which no card payment can be
			"amount, 25, 25.03, 0" })
	void theServerWorksOutTheDiscount(String kind, String value, String discount, String total) throws Exception {
		promo("TEST-A", "%s = %s".formatted(kind, value));
		var answer = apply(alice, " test-a ").andExpect(status().isOk()).andExpect(jsonPath("$.payment.promoCode").value("TEST-A"));
		assertThat(number(answer, "$.payment.promoDiscount")).isEqualByComparingTo(discount);
		assertThat(number(answer, "$.total")).isEqualByComparingTo(total);
		assertThat(number(answer, "$.payment.due")).isEqualByComparingTo(total);
	}

	@Test
	void anExpiredUnknownOrUsedUpCodeIsRefused() throws Exception {
		promo("TEST-OLD", "percent = 10, expires_on = current_date - 2");
		promo("TEST-LAST-DAY", "percent = 10, expires_on = (now() AT TIME ZONE 'Africa/Tunis')::date");
		promo("TEST-ONCE", "percent = 10, max_uses = 1");
		apply(alice, "TEST-OLD").andExpect(status().isConflict());
		apply(alice, "TEST-NOPE").andExpect(status().isBadRequest());
		apply(alice, "").andExpect(status().isBadRequest());
		apply(alice, "TEST-LAST-DAY").andExpect(status().isOk());

		apply(alice, "TEST-ONCE").andExpect(status().isOk());
		apply(alice, "TEST-ONCE").andExpect(status().isOk()); // the same booking again isn't a second use
		long first = booking;
		aliceHolds(seats.get(5));
		apply(alice, "TEST-ONCE").andExpect(status().isConflict());
		// The first hold ends without a payment, so its use is free again
		expire(first);
		holds.releaseExpired();
		apply(alice, "TEST-ONCE").andExpect(status().isOk());
		// Paid is used for good
		checkout(alice);
		webhook(COMPLETED);
		aliceHolds(seats.get(6));
		apply(alice, "TEST-ONCE").andExpect(status().isConflict());
	}

	@Test
	void twoPeopleCantBothTakeTheLastUse() throws Exception {
		promo("TEST-ONCE", "percent = 10, max_uses = 1");
		long bobs = bookingId(hold(bob, seats.get(5)));
		for (int round = 0; round < 5; round++) {
			db.sql("UPDATE bookings SET promo_code_id = NULL WHERE id IN (?, ?)").params(booking, bobs).update();
			assertThat(together(() -> apply(alice, booking, "TEST-ONCE"), () -> apply(bob, bobs, "TEST-ONCE"))).containsExactlyInAnyOrder(200, 409);
		}
	}

	@Test
	void onlyTheOwnerAndOnlyBeforePaying() throws Exception {
		promo("TEST-A", "percent = 10");
		send("POST", "/api/bookings/" + booking + "/codes", "{\"code\":\"TEST-A\"}", null).andExpect(status().isUnauthorized());
		apply(bob, "TEST-A").andExpect(status().isNotFound());
		send("DELETE", "/api/bookings/" + booking + "/codes", "", user(bob)).andExpect(status().isNotFound());

		apply(alice, "TEST-A");
		var removed = send("DELETE", "/api/bookings/" + booking + "/codes", "", user(alice)).andExpect(status().isOk())
			.andExpect(jsonPath("$.payment.promoCode").isEmpty());
		assertThat(number(removed, "$.total")).isEqualByComparingTo("25.03");

		checkout(alice); // Stripe's page has the price now
		apply(alice, "TEST-A").andExpect(status().isConflict());
		send("DELETE", "/api/bookings/" + booking + "/codes", "", user(alice)).andExpect(status().isConflict());

		aliceHolds(seats.get(5));
		expire(booking);
		apply(alice, "TEST-A").andExpect(status().isConflict());
	}

	@Test
	void guessingCodesIsLimited() throws Exception {
		boolean limited = false;
		for (int i = 0; i < 21 && !limited; i++) {
			limited = apply(alice, "GUESS-" + i).andReturn().getResponse().getStatus() == 429;
		}
		assertThat(limited).isTrue();
	}

	@Test
	void changingTheSnacksUpdatesTheDiscount() throws Exception {
		promo("TEST-HALF", "percent = 50");
		long popcorn = insert("INSERT INTO snacks (name, description, kind, price, available) VALUES ('test popcorn', 'x', 'SNACK', 10, TRUE)");
		giftCard("GIFT-AAAA", "20");
		apply(alice, "TEST-HALF");
		apply(alice, "GIFT-AAAA");
		var more = order(popcorn, 2).andExpect(status().isOk()); // 45.03, half is 22.52
		assertThat(number(more, "$.total")).isEqualByComparingTo("22.51");
		assertThat(number(more, "$.payment.giftCard")).isEqualByComparingTo("20");
		assertThat(number(more, "$.payment.due")).isEqualByComparingTo("2.51");
		var less = send("PUT", "/api/bookings/" + booking + "/snacks", "{\"quantities\":{}}", user(alice));
		assertThat(number(less, "$.total")).isEqualByComparingTo("12.51");
		assertThat(number(less, "$.payment.giftCard")).isEqualByComparingTo("12.51");
		assertThat(number(less, "$.payment.due")).isZero();
	}

	// Gift cards

	@Test
	void stripeChargesTheRestAndTheInvoiceShowsBoth() throws Exception {
		promo("TEST-FIVE", "amount = 5");
		giftCard("GIFT-AAAA", "10");
		apply(alice, "TEST-FIVE");
		apply(alice, "gift-aaaa").andExpect(status().isOk());
		checkout(alice).andExpect(jsonPath("$.url").value("https://pay.test/1"));
		ArgumentCaptor<BigDecimal> discount = ArgumentCaptor.forClass(BigDecimal.class);
		verify(stripe).createSession(any(), any(), any(), any(), discount.capture(), any());
		assertThat(discount.getValue()).isEqualByComparingTo("15");
		webhook(COMPLETED).andExpect(status().isOk());
		// Deleting the code later doesn't change what was invoiced
		db.sql("DELETE FROM promo_codes WHERE code = 'TEST-FIVE'").update();
		assertThat(invoice()).contains("Promo codeTEST-FIVE-TND 5.000", "Total paidTND 20.030", "Paid with a gift cardTND 10.000",
				"Paid by cardTND 10.030");
		// Points for the price after the promo code, however it was paid
		send("GET", "/api/me/loyalty", "", user(alice)).andExpect(jsonPath("$.points").value(20));
	}

	@Test
	void aFullyCoveredBookingIsPaidWithoutStripe() throws Exception {
		giftCard("GIFT-AAAA", "50");
		apply(alice, "GIFT-AAAA");
		assertThat(bookingStatus(booking)).isEqualTo("HELD");
		checkout(bob).andExpect(status().isNotFound());
		checkout(alice).andExpect(status().isOk()).andExpect(jsonPath("$.url").value("/bookings/" + booking + "/success"));
		verify(stripe, never()).createSession(any(), any(), any(), any(), any(), any());
		assertThat(bookingStatus(booking)).isEqualTo("PAID");
		assertThat(invoice()).contains("Paid with a gift cardTND 25.030", "Paid by cardTND 0.000");
		checkout(alice).andExpect(status().isConflict());

		// 24.97 is left for the next booking
		aliceHolds(seats.get(6), seats.get(7), seats.get(8)); // 30.03
		assertThat(number(apply(alice, "GIFT-AAAA"), "$.payment.giftCard")).isEqualByComparingTo("24.97");
		aliceHolds(seats.get(9));
		apply(alice, "GIFT-AAAA").andExpect(status().isConflict());
	}

	@Test
	void anExpiredHoldDoesNotPayWithoutStripe() throws Exception {
		giftCard("GIFT-AAAA", "50");
		apply(alice, "GIFT-AAAA");
		expire(booking);
		checkout(alice).andExpect(status().isConflict());
		assertThat(bookingStatus(booking)).isEqualTo("HELD");
	}

	@Test
	void enoughIsLeftForTheSmallestCardPayment() throws Exception {
		giftCard("GIFT-AAAA", "25"); // 0.03 would be left
		var answer = apply(alice, "GIFT-AAAA");
		assertThat(number(answer, "$.payment.giftCard")).isEqualByComparingTo("24.53");
		assertThat(number(answer, "$.payment.due")).isEqualByComparingTo("0.50");
	}

	@Test
	void moneyComesBackWhenAHoldEndsOrIsRefunded() throws Exception {
		giftCard("GIFT-AAAA", "20");
		apply(alice, "GIFT-AAAA");
		checkout(alice);
		expire(booking);
		holds.releaseExpired();
		webhook(COMPLETED); // too late: refunded
		assertThat(bookingStatus(booking)).isEqualTo("REFUNDED");
		aliceHolds(seats.get(0), seats.get(1));
		assertThat(number(apply(alice, "GIFT-AAAA"), "$.payment.giftCard")).isEqualByComparingTo("20");
	}

	@Test
	void theSameMoneyCantBeSpentTwice() throws Exception {
		long card = giftCard("GIFT-AAAA", "10");
		long bobs = bookingId(hold(bob, seats.get(5))); // 10.01
		for (int round = 0; round < 5; round++) {
			db.sql("UPDATE bookings SET gift_card_id = NULL, gift_card_amount = 0 WHERE id IN (?, ?)").params(booking, bobs).update();
			together(() -> apply(alice, booking, "GIFT-AAAA"), () -> apply(bob, bobs, "GIFT-AAAA"));
			assertThat(db.sql("SELECT sum(gift_card_amount) FROM bookings WHERE gift_card_id = ?").param(card).query(BigDecimal.class).single())
				.isLessThanOrEqualTo(BigDecimal.TEN);
		}
	}

	@Test
	void giftCardsAreBoughtWithStripeAndSentByEmail() throws Exception {
		when(stripe.createGiftCardSession(any(), any(), any())).thenReturn(new CheckoutSession("cs_gift", "https://pay.test/gift"));
		send("GET", "/api/gift-cards", "", null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(4)));
		buy("50", FRIEND, null).andExpect(status().isUnauthorized());
		buy("49", FRIEND, user(alice)).andExpect(status().isBadRequest());
		buy("50", "nobody", user(alice)).andExpect(status().isBadRequest());
		buy("50", FRIEND, user(alice)).andExpect(status().isOk()).andExpect(jsonPath("$.url").value("https://pay.test/gift"));
		long card = db.sql("SELECT id FROM gift_cards WHERE buyer_id = ?").param(alice).query(Long.class).single();
		verify(stripe).createGiftCardSession(eq(card), eq(new BigDecimal("50")), any());
		send("GET", "/api/me/gift-cards", "", user(alice)).andExpect(jsonPath("$[0].paidAt").isEmpty());
		send("GET", "/api/me/gift-cards", "", user(bob)).andExpect(jsonPath("$", hasSize(0)));
		assertThat(code(card)).isNull();

		giftEvent(COMPLETED, card, "cs_other", "paid");
		giftEvent(COMPLETED, card, "cs_gift", "unpaid");
		assertThat(code(card)).isNull();
		giftEvent(COMPLETED, card, "cs_gift", "paid").andExpect(status().isOk());
		String code = code(card);
		assertThat(code).matches("GIFT-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}");
		giftEvent(COMPLETED, card, "cs_gift", "paid").andExpect(status().isOk());
		giftEvent(EXPIRED, card, "cs_gift", "unpaid").andExpect(status().isOk());
		assertThat(code(card)).as("later events change nothing").isEqualTo(code);

		var gift = mail.await(FRIEND, "You received a CinemaKo gift card", code);
		assertThat(gift.text()).contains(ALICE, "TND 50.000", "Happy <b>birthday</b>");
		assertThat(gift.html()).contains("Happy &lt;b&gt;birthday&lt;/b&gt;");
		mail.await(ALICE, "Your gift card is on its way", code);
		mail.assertCount(1, FRIEND, "", "");

		// The buyer can see that it is paid, but the code is only in the emails
		send("GET", "/api/me/gift-cards", "", user(alice)).andExpect(jsonPath("$[0].paidAt").isNotEmpty())
			.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(code))));
		var paid = apply(alice, code);
		assertThat(number(paid, "$.payment.due")).isZero();

		events.publishEvent(new AccountDeleted(alice));
		assertThat(code(card)).isEqualTo(code);
		send("GET", "/api/me/gift-cards", "", user(alice)).andExpect(jsonPath("$[0].recipientEmail").isEmpty());
	}

	@Test
	void aGiftCardThatIsNeverPaidDisappears() throws Exception {
		when(stripe.createGiftCardSession(any(), any(), any())).thenReturn(new CheckoutSession("cs_gift", "https://pay.test/gift"));
		buy("20", FRIEND, user(alice));
		long card = db.sql("SELECT id FROM gift_cards WHERE buyer_id = ?").param(alice).query(Long.class).single();
		giftEvent(EXPIRED, card, "cs_gift", "unpaid").andExpect(status().isOk());
		send("GET", "/api/me/gift-cards", "", user(alice)).andExpect(jsonPath("$", hasSize(0)));
	}

	// An address nobody confirmed

	@ParameterizedTest
	@ValueSource(strings = { "holds", "waitlist", "hall", "gift" })
	void withoutAConfirmedEmailYouCanOnlyBrowse(String what) throws Exception {
		db.sql("UPDATE users SET email_verified = FALSE WHERE id = ?").param(bob).update();
		send("GET", "/api/showtimes/" + showtime + "/seats", "", user(bob)).andExpect(status().isOk());
		(switch (what) {
			case "holds" -> hold(bob, seats.get(5));
			case "waitlist" -> send("POST", "/api/showtimes/" + showtime + "/waitlist", "", user(bob));
			case "hall" -> send("POST", "/api/hall-requests",
					"{\"hallId\":%d,\"startsAt\":\"2099-01-01T10:00:00Z\",\"endsAt\":\"2099-01-01T12:00:00Z\",\"guestCount\":5}".formatted(hall), user(bob));
			default -> buy("50", FRIEND, user(bob));
		}).andExpect(status().isForbidden()).andExpect(jsonPath("$.detail", startsWith("Confirm your email address first")));
		assertThat(seatStatus(5)).isEqualTo("FREE");
	}

	private void promo(String code, String values) {
		db.sql("INSERT INTO promo_codes (code, percent) VALUES (?, 1)").param(code).update();
		db.sql("UPDATE promo_codes SET " + (values.startsWith("amount") ? "percent = NULL, " : "") + values + " WHERE code = ?").param(code).update();
	}

	private long giftCard(String code, String amount) {
		return insert("INSERT INTO gift_cards (buyer_id, amount, code, paid_at) VALUES (%d, %s, '%s', now())".formatted(bob, amount, code));
	}

	private String code(long card) {
		return db.sql("SELECT coalesce(code, '') FROM gift_cards WHERE id = ?").param(card).query(String.class).single()
			.transform(code -> code.isEmpty() ? null : code);
	}

	private String invoice() throws Exception {
		var email = mail.await(ALICE, "Your booking is confirmed", "Booking: " + booking + "\n");
		byte[] pdf = email.attachments().entrySet().stream().filter(file -> file.getKey().endsWith(".pdf")).findFirst().orElseThrow().getValue();
		try (var reader = new PdfReader(pdf)) {
			return new PdfTextExtractor(reader).getTextFromPage(1).replaceAll("[\\s\\u00a0]+", " ");
		}
	}

	private ResultActions giftEvent(String type, long card, String session, String paymentStatus) throws Exception {
		return signed(payload(type, card, session, paymentStatus).replace("booking_id", "gift_card_id"));
	}

	private ResultActions buy(String amount, String to, RequestPostProcessor who) throws Exception {
		return send("POST", "/api/gift-cards", "{\"amount\":%s,\"recipientEmail\":\"%s\",\"message\":\"Happy <b>birthday</b>\"}".formatted(amount, to), who);
	}

	private ResultActions order(long snack, int quantity) throws Exception {
		return send("PUT", "/api/bookings/" + booking + "/snacks", "{\"quantities\":{\"%d\":%d}}".formatted(snack, quantity), user(alice));
	}

	private ResultActions apply(long user, String code) throws Exception {
		return apply(user, booking, code);
	}

	private ResultActions apply(long user, long booking, String code) throws Exception {
		return send("POST", "/api/bookings/" + booking + "/codes", "{\"code\":\"" + code + "\"}", user(user));
	}

	private ResultActions send(String method, String path, String body, RequestPostProcessor who) throws Exception {
		var request = request(HttpMethod.valueOf(method), path).contentType(MediaType.APPLICATION_JSON).content(body);
		return mvc.perform(who == null ? request : request.with(who));
	}

	private static List<Integer> together(Callable<ResultActions> one, Callable<ResultActions> other) throws Exception {
		try (var threads = Executors.newFixedThreadPool(2)) {
			return threads.invokeAll(List.of(one, other)).stream().map(result -> result.resultNow().andReturn().getResponse().getStatus()).toList();
		}
	}

	private static BigDecimal number(ResultActions answer, String path) throws Exception {
		return new BigDecimal(JsonPath.read(answer.andReturn().getResponse().getContentAsString(), path).toString());
	}

	private static RequestPostProcessor admin() {
		return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
	}

}
