package com.cinema.booking;

import java.util.List;

import com.cinema.mail.RecordingMailSender;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The menu, snack orders, pickup codes and loyalty points. */
class SnackTests extends BookingTestBase {

	@Autowired RecordingMailSender mail;
	@Autowired HoldService holds;

	long popcorn;
	long combo;
	long gone;

	@BeforeEach
	void setUp() throws Exception {
		popcorn = insertSnack("test popcorn", "SNACK", "6.50", true);
		combo = insertSnack("test combo", "COMBO", "12.00", true);
		gone = insertSnack("test gone", "SNACK", "1.00", false);
		aliceHoldsTwoSeats(); // 25.03
	}

	@AfterEach
	void deleteSnacks() {
		db.sql("DELETE FROM snacks WHERE name LIKE 'test %'").update();
	}

	@Test
	void adminsManageTheMenuAndCustomersOnlySeeWhatIsOnSale() throws Exception {
		mvc.perform(get("/api/snacks")).andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.id == " + popcorn + ")]", hasSize(1)))
			.andExpect(jsonPath("$[?(@.id == " + gone + ")]", hasSize(0)));
		mvc.perform(get("/api/admin/snacks").with(admin())).andExpect(jsonPath("$[?(@.id == " + gone + ")]", hasSize(1)));

		String snack = "{\"name\":\"test %s\",\"description\":\"x\",\"kind\":\"SNACK\",\"price\":%s,\"imageUrl\":\"%s\",\"available\":true}";
		String valid = snack.formatted("crisps", "3.20", "https://example.com/a.jpg");
		mvc.perform(json(post("/api/admin/snacks"), valid).with(user(alice))).andExpect(status().isForbidden());
		mvc.perform(json(post("/api/admin/snacks"), valid)).andExpect(status().isUnauthorized());
		mvc.perform(json(post("/api/admin/snacks"), snack.formatted("x", "0", "https://example.com/a.jpg")).with(admin())).andExpect(status().isBadRequest());
		mvc.perform(json(post("/api/admin/snacks"), snack.formatted("x", "1", "javascript:alert(1)")).with(admin())).andExpect(status().isBadRequest());
		String created = mvc.perform(json(post("/api/admin/snacks"), valid).with(admin())).andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		int id = JsonPath.read(created, "$.id");
		mvc.perform(json(put("/api/admin/snacks/" + id), snack.formatted("nuts", "4", "/snacks/popcorn.svg")).with(admin()))
			.andExpect(status().isOk()).andExpect(jsonPath("$.name").value("test nuts"));
		mvc.perform(delete("/api/admin/snacks/" + id).with(admin())).andExpect(status().isNoContent());
	}

	@Test
	void theServerAddsSnacksToTheTotalAndToStripe() throws Exception {
		// A price sent by the browser is ignored
		order(alice, "{\"quantities\":{\"%d\":2,\"%d\":1},\"total\":0.01}".formatted(popcorn, combo)).andExpect(status().isOk())
			.andExpect(jsonPath("$.total").value(50.03)).andExpect(jsonPath("$.snacks[?(@.snackId == " + popcorn + ")].total").value(13.0));
		// A new order replaces the old one
		order(alice, quantities(popcorn, 2)).andExpect(jsonPath("$.total").value(38.03)).andExpect(jsonPath("$.snacks", hasSize(1)));

		// Already ordered at this price
		db.sql("UPDATE snacks SET price = 99 WHERE id = ?").param(popcorn).update();
		checkout(alice).andExpect(status().isOk());
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<BookingRepository.SnackRow>> lines = ArgumentCaptor.forClass(List.class);
		verify(stripe).createSession(any(), any(), any(), lines.capture(), any(), any());
		assertThat(lines.getValue()).singleElement().satisfies(line -> {
			assertThat(line.price()).isEqualByComparingTo("6.50");
			assertThat(line.quantity()).isEqualTo(2);
		});

		// Stripe's page has the total now
		order(alice, "{\"quantities\":{}}").andExpect(status().isConflict());
	}

	@Test
	void ordersNeedTheOwnerAnActiveHoldAndSaneContents() throws Exception {
		mvc.perform(json(put("/api/bookings/" + booking + "/snacks"), quantities(popcorn, 1))).andExpect(status().isUnauthorized());
		order(bob, quantities(popcorn, 1)).andExpect(status().isNotFound());
		for (int quantity : new int[] { 0, -1, 11 }) {
			order(alice, quantities(popcorn, quantity)).andExpect(status().isBadRequest());
		}
		order(alice, "{}").andExpect(status().isBadRequest());
		order(alice, quantities(gone, 1)).andExpect(status().isConflict());
		order(alice, quantities(Long.MAX_VALUE, 1)).andExpect(status().isConflict());
		expire(booking);
		order(alice, quantities(popcorn, 1)).andExpect(status().isConflict());
		assertThat(db.sql("SELECT count(*) FROM booking_snacks WHERE booking_id = ?").param(booking).query(Integer.class).single()).isZero();
	}

	@Test
	void ticketEmailAndInvoiceHaveTheSnacksAndTheCodeWorksOnce() throws Exception {
		order(alice, quantities(popcorn, 2));
		assertThat(pickupCode()).isNull();
		pay();
		String code = pickupCode();
		assertThat(code).matches("[A-HJ-NP-Z2-9]{6}");
		webhook(COMPLETED);
		assertThat(pickupCode()).as("a repeated webhook changes nothing").isEqualTo(code);

		// Deleting a snack from the menu leaves orders alone
		mvc.perform(delete("/api/admin/snacks/" + popcorn).with(admin())).andExpect(status().isNoContent());
		mvc.perform(get("/api/me/bookings").with(user(alice))).andExpect(jsonPath("$[0].pickupCode").value(code))
			.andExpect(jsonPath("$[0].snacks[0].name").value("test popcorn"));

		var confirmed = mail.await("hold-alice@test.local", "Your booking is confirmed", "Booking: " + booking);
		assertThat(confirmed.text()).contains("test popcorn × 2", "Snack pickup code: " + code);
		byte[] pdf = confirmed.attachments().entrySet().stream().filter(file -> file.getKey().endsWith(".pdf")).findFirst().orElseThrow().getValue();
		try (var reader = new PdfReader(pdf)) {
			assertThat(new PdfTextExtractor(reader).getTextFromPage(1).replaceAll("[\\s\\u00a0]+", " "))
				.contains("test popcorn", "TND 6.500 × 2", "TND 13.000", "TND 38.030");
		}

		collect(code, user(alice)).andExpect(status().isForbidden());
		collect("ZZZZZ", admin()).andExpect(status().isBadRequest());
		collect(" " + code.toLowerCase() + " ", admin()).andExpect(status().isOk()).andExpect(jsonPath("$.snacks[0].quantity").value(2));
		collect(code, admin()).andExpect(status().isConflict());
	}

	@Test
	void bookingsWithoutSnacksHaveNoCode() throws Exception {
		pay();
		assertThat(bookingStatus(booking)).isEqualTo("PAID");
		assertThat(pickupCode()).isNull();
	}

	@Test
	void onePointPerWholeDinarOfPaidBookingsOnly() throws Exception {
		assertPoints(0);
		order(alice, quantities(popcorn, 1)); // 31.53
		assertPoints(0);
		pay();
		webhook(COMPLETED);
		assertPoints(31);
		insertPaid("9.99");
		assertPoints(40);
		db.sql("UPDATE bookings SET status = 'REFUNDED' WHERE id = ?").param(booking).update();
		assertPoints(9);
		mvc.perform(get("/api/me/loyalty")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/me/loyalty").with(user(bob))).andExpect(jsonPath("$.points").value(0));
	}

	@Test
	void aFreeSnackTakesPointsThatComeBackIfTheHoldEnds() throws Exception {
		String free = "{\"quantities\":{},\"freeSnackId\":%d}";
		insertPaid("99.99");
		order(alice, free.formatted(popcorn)).andExpect(status().isConflict());
		insertPaid("101.00"); // 99 + 101 = 200 points
		order(alice, free.formatted(combo)).andExpect(status().isBadRequest());
		order(alice, free.formatted(gone)).andExpect(status().isConflict());

		order(alice, free.formatted(popcorn)).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(25.03))
			.andExpect(jsonPath("$.snacks[0].points").value(100));
		assertPoints(100);
		order(alice, free.formatted(popcorn)).andExpect(status().isOk()); // the same order again doesn't cost twice
		assertPoints(100);

		// The points left pay for one more, not two
		long first = booking;
		aliceHolds(seats.get(5));
		order(alice, free.formatted(popcorn)).andExpect(status().isOk());
		assertPoints(0);
		aliceHolds(seats.get(6));
		order(alice, free.formatted(popcorn)).andExpect(status().isConflict());

		expire(first);
		holds.releaseExpired();
		assertPoints(100);
	}

	private void pay() throws Exception {
		checkout(alice).andExpect(status().isOk());
		webhook(COMPLETED).andExpect(status().isOk());
	}

	private void assertPoints(int points) throws Exception {
		mvc.perform(get("/api/me/loyalty").with(user(alice))).andExpect(status().isOk()).andExpect(jsonPath("$.points").value(points));
	}

	private void insertPaid(String total) {
		insert("INSERT INTO bookings (user_id, showtime_id, status, total, paid_at) VALUES (%d, %d, 'PAID', %s, now())".formatted(alice, showtime, total));
	}

	private long insertSnack(String name, String kind, String price, boolean available) {
		return insert("INSERT INTO snacks (name, description, kind, price, available) VALUES ('%s', 'x', '%s', %s, %s)".formatted(name, kind, price, available));
	}

	private String pickupCode() {
		return db.sql("SELECT coalesce(pickup_code, '') FROM bookings WHERE id = ?").param(booking).query(String.class).single()
			.transform(code -> code.isEmpty() ? null : code);
	}

	private static String quantities(long snack, int quantity) {
		return "{\"quantities\":{\"%d\":%d}}".formatted(snack, quantity);
	}

	private ResultActions order(long user, String body) throws Exception {
		return mvc.perform(json(put("/api/bookings/" + booking + "/snacks"), body).with(user(user)));
	}

	private ResultActions collect(String code, RequestPostProcessor who) throws Exception {
		return mvc.perform(json(post("/api/admin/snacks/pickup"), "{\"code\":\"" + code + "\"}").with(who));
	}

	private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
			org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String body) {
		return request.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private static RequestPostProcessor admin() {
		return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
	}

}
