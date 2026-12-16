package com.cinema.booking;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;

import javax.imageio.ImageIO;

import com.cinema.auth.AuthRateLimiter;
import com.cinema.booking.StripeGateway.CheckoutSession;
import com.cinema.mail.RecordingMailSender;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.jayway.jsonpath.JsonPath;
import com.stripe.net.Webhook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Not @Transactional: competing requests need committed data. Creates its own rows and deletes them afterwards. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(RecordingMailSender.class)
abstract class BookingTestBase {

	static final String COMPLETED = "checkout.session.completed";
	static final String EXPIRED = "checkout.session.expired";

	@MockitoBean StripeGateway stripe;
	@Value("${app.stripe-webhook-secret}") String webhookSecret;

	@Autowired MockMvc mvc;
	@Autowired JdbcClient db;
	@Autowired AuthRateLimiter rateLimiter;

	long alice;
	long bob;
	long hall;
	long movie;
	long showtime;
	/** 12 seats: STANDARD, VIP, unpaired COUPLE, WHEELCHAIR, 6 STANDARD, then a linked COUPLE pair. */
	List<Long> seats;
	/** Alice's latest hold. */
	long booking;
	String session;

	@BeforeEach
	void createFixtures() {
		// Every test logs the same people in, so each starts a new minute for the limits
		ReflectionTestUtils.setField(rateLimiter, "currentMinute", 0L);
		alice = insert("INSERT INTO users (email, password_hash, role, language, email_verified) VALUES ('hold-alice@test.local', 'x', 'CUSTOMER', 'en', TRUE)");
		bob = insert("INSERT INTO users (email, password_hash, role, language, email_verified) VALUES ('hold-bob@test.local', 'x', 'CUSTOMER', 'en', TRUE)");
		hall = insert("INSERT INTO halls (name) VALUES ('hold-test-hall')");
		movie = insert("INSERT INTO movies (title, description, genre, duration_minutes) VALUES ('hold-test', 'x', 'x', 90)");
		showtime = insert("INSERT INTO showtimes (movie_id, hall_id, starts_at, base_price) VALUES (%d, %d, now() + interval '1 day', 10.01)"
			.formatted(movie, hall));
		db.sql("""
				INSERT INTO seats (hall_id, row_label, number, type, x, y, z)
				SELECT ?, 'A', n, CASE n WHEN 2 THEN 'VIP' WHEN 3 THEN 'COUPLE' WHEN 4 THEN 'WHEELCHAIR' WHEN 11 THEN 'COUPLE' WHEN 12 THEN 'COUPLE' ELSE 'STANDARD' END, n, 0, 5
				FROM generate_series(1, 12) n
				""").param(hall).update();
		seats = db.sql("SELECT id FROM seats WHERE hall_id = ? ORDER BY number").param(hall).query(Long.class).list();
		db.sql("UPDATE seats SET pair_id = ? WHERE id = ?").params(seats.get(11), seats.get(10)).update();
		db.sql("UPDATE seats SET pair_id = ? WHERE id = ?").params(seats.get(10), seats.get(11)).update();
	}

	@AfterEach
	void deleteFixtures() {
		db.sql("DELETE FROM bookings WHERE showtime_id = ?").param(showtime).update();
		db.sql("DELETE FROM showtimes WHERE id = ?").param(showtime).update();
		db.sql("DELETE FROM seats WHERE hall_id = ?").param(hall).update();
		db.sql("DELETE FROM halls WHERE id = ?").param(hall).update();
		db.sql("DELETE FROM movies WHERE id = ?").param(movie).update();
		db.sql("DELETE FROM users WHERE id IN (?, ?)").params(alice, bob).update();
	}

	long insert(String sql) {
		return db.sql(sql + " RETURNING id").query(Long.class).single();
	}

	void expire(long booking) {
		db.sql("UPDATE bookings SET hold_expires_at = now() - interval '1 second' WHERE id = ?").param(booking).update();
	}

	String bookingStatus(long booking) {
		return db.sql("SELECT status FROM bookings WHERE id = ?").param(booking).query(String.class).single();
	}

	String seatStatus(int index) throws Exception {
		String json = mvc.perform(get("/api/showtimes/" + showtime + "/seats")).andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		return JsonPath.read(json, "$[" + index + "].status");
	}

	ResultActions hold(long user, Long... seatIds) throws Exception {
		return hold(user, "{\"seatIds\":%s}".formatted(List.of(seatIds)));
	}

	ResultActions hold(long user, String body) throws Exception {
		return mvc.perform(post("/api/showtimes/" + showtime + "/holds").with(user(user))
			.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	static RequestPostProcessor user(long id) {
		return jwt().jwt(token -> token.subject(String.valueOf(id)));
	}

	static long bookingId(ResultActions result) throws Exception {
		return JsonPath.<Integer>read(result.andReturn().getResponse().getContentAsString(), "$.bookingId");
	}

	void aliceHoldsTwoSeats() throws Exception {
		aliceHolds(seats.get(0), seats.get(1));
	}

	void aliceHolds(Long... seatIds) throws Exception {
		booking = bookingId(hold(alice, seatIds).andExpect(status().isCreated()));
		session = "cs_test_" + booking;
		when(stripe.createSession(any(), any(), any(), any(), any(), any())).thenReturn(new CheckoutSession(session, "https://pay.test/1"));
	}

	ResultActions checkout(long user) throws Exception {
		return mvc.perform(post("/api/bookings/" + booking + "/checkout").with(user(user)));
	}

	ResultActions verifyTicket(String token) throws Exception {
		return mvc.perform(post("/api/admin/tickets/verify")
			.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
			.contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + token + "\"}"));
	}

	ResultActions webhook(String type) throws Exception {
		return signed(payload(type, booking, session, "paid"));
	}

	ResultActions paymentFails() throws Exception {
		return signed("""
				{"id":"evt_1","object":"event","api_version":"2020-08-27","type":"payment_intent.payment_failed","data":{"object":{
				"id":"pi_test","object":"payment_intent","metadata":{"booking_id":"%d"}}}}""".formatted(booking));
	}

	ResultActions signed(String payload) throws Exception {
		return send(payload, signature(payload, webhookSecret, Instant.now().getEpochSecond()));
	}

	ResultActions send(String payload, String signature) throws Exception {
		return mvc.perform(post("/api/stripe/webhook").contentType(MediaType.APPLICATION_JSON)
			.header("Stripe-Signature", signature).content(payload));
	}

	static String signature(String payload, String secret, long timestamp) throws Exception {
		return "t=" + timestamp + ",v1=" + Webhook.Util.computeHmacSha256(secret, timestamp + "." + payload);
	}

	/** An old api_version, because a Stripe account's version rarely matches the library's. */
	static String payload(String type, long bookingId, String session, String paymentStatus) {
		return """
				{"id":"evt_1","object":"event","api_version":"2020-08-27","type":"%s","data":{"object":{
				"id":"%s","object":"checkout.session","payment_intent":"pi_test","payment_status":"%s",
				"metadata":{"booking_id":"%d"}}}}""".formatted(type, session, paymentStatus, bookingId);
	}

	static String readQr(byte[] png) throws Exception {
		var image = ImageIO.read(new ByteArrayInputStream(png));
		int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
		var source = new RGBLuminanceSource(image.getWidth(), image.getHeight(), pixels);
		return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText();
	}

}
