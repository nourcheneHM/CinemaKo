package com.cinema.booking;

import java.time.Instant;
import java.util.Map;
import java.util.regex.Pattern;

import com.cinema.mail.RecordingMailSender;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Uses real logins, unlike the other booking tests, because most of these rules are about them. */
class AccountTests extends BookingTestBase {

	private static final String ALICE = "hold-alice@test.local";
	private static final String NEW_EMAIL = "acct-test-new@test.local";
	private static final String PASSWORD = "correct-horse";
	private static final String NEW_PASSWORD = "battery staple 9";
	private static final String RESET = "Choose a new password";
	private static final String CONFIRM = "Confirm your new email address";
	private static final String WELCOME = "Welcome to CinemaKo";
	private static final String CHANGED = "Your password was changed";
	private static int ips;

	@Autowired RecordingMailSender mail;
	@Autowired PasswordEncoder passwordEncoder;
	@Autowired JwtEncoder jwtEncoder;

	private String token;

	@BeforeEach
	void logAliceIn() throws Exception {
		mail.clear();
		db.sql("UPDATE users SET password_hash = ? WHERE id = ?").params(passwordEncoder.encode(PASSWORD), alice).update();
		token = token(login(ALICE, PASSWORD).andExpect(status().isOk()));
	}

	@AfterEach
	void deleteOwnRows() {
		db.sql("DELETE FROM hall_requests WHERE hall_id = ?").param(hall).update();
		db.sql("DELETE FROM users WHERE email LIKE 'acct-test-%'").update();
	}

	// Profile

	@Test
	void profileCanBeReadAndEdited() throws Exception {
		call("GET", "/api/me", token, Map.of()).andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(ALICE)).andExpect(jsonPath("$.language").value("en"))
			.andExpect(jsonPath("$.passwordHash").doesNotExist());

		call("PUT", "/api/me", token, Map.of("name", " Alice B ", "phone", "+216 20 000 000"))
			.andExpect(status().isOk());
		call("GET", "/api/me", token, Map.of()).andExpect(jsonPath("$.name").value("Alice B"))
			.andExpect(jsonPath("$.phone").value("+216 20 000 000"));

		call("GET", "/api/me", null, Map.of()).andExpect(status().isUnauthorized());
	}

	@Test
	void profileRejectsInvalidInputAndIgnoresTheEmail() throws Exception {
		call("PUT", "/api/me", token, Map.of("phone", "call me")).andExpect(status().isBadRequest());
		call("PUT", "/api/me/preferences", token, Map.of("language", "xx")).andExpect(status().isBadRequest());
		call("PUT", "/api/me", token, Map.of("name", "x".repeat(101))).andExpect(status().isBadRequest());
		call("PUT", "/api/me", token, Map.of("email", NEW_EMAIL));
		assertThat(email()).isEqualTo(ALICE);
	}

	@Test
	void preferencesAreSavedOneAtATime() throws Exception {
		call("PUT", "/api/me/preferences", token, Map.of("theme", "dark")).andExpect(status().isOk())
			.andExpect(jsonPath("$.theme").value("dark")).andExpect(jsonPath("$.language").value("en"));
		call("PUT", "/api/me/preferences", token, Map.of("language", "ar")).andExpect(status().isOk())
			.andExpect(jsonPath("$.theme").value("dark")).andExpect(jsonPath("$.language").value("ar"));
		call("PUT", "/api/me/preferences", token, Map.of("theme", "pink")).andExpect(status().isBadRequest());
		call("PUT", "/api/me/preferences", null, Map.of("theme", "dark")).andExpect(status().isUnauthorized());
	}

	@Test
	void newAccountsAreFrenchUnlessTheySayOtherwise() throws Exception {
		String french = token(register("acct-test-fr@test.local", PASSWORD));
		call("GET", "/api/me", french, Map.of()).andExpect(jsonPath("$.language").value("fr")).andExpect(jsonPath("$.theme").value("system"));
		String arabic = token(call("POST", "/api/auth/register", null,
				Map.of("email", "acct-test-ar@test.local", "password", PASSWORD, "language", "ar", "theme", "light")));
		call("GET", "/api/me", arabic, Map.of()).andExpect(jsonPath("$.language").value("ar")).andExpect(jsonPath("$.theme").value("light"));
	}

	// Confirming the address

	@Test
	void newAccountsConfirmTheirAddressWithTheLinkInTheWelcomeEmail() throws Exception {
		String fresh = token(call("POST", "/api/auth/register", null, Map.of("email", NEW_EMAIL, "password", PASSWORD, "language", "en")));
		call("GET", "/api/me", fresh, Map.of()).andExpect(jsonPath("$.emailVerified").value(false));
		assertThat(book(fresh)).isEqualTo(403);

		assertThat(mail.await(NEW_EMAIL, WELCOME, "#").text()).contains("/verify-email#");
		// Another link so soon would only fill the inbox
		call("POST", "/api/me/verify-email", fresh, Map.of()).andExpect(status().isNoContent());
		mail.assertCount(1, NEW_EMAIL, WELCOME, "");

		String first = linkToken(NEW_EMAIL, WELCOME);
		db.sql("UPDATE account_tokens SET expires_at = now() + interval '28 minutes' WHERE purpose = 'VERIFY_EMAIL'").update();
		mail.clear();
		call("POST", "/api/me/verify-email", fresh, Map.of()).andExpect(status().isNoContent());
		String second = linkToken(NEW_EMAIL, WELCOME);
		verifyEmail(first).andExpect(status().isBadRequest()); // replaced by the second
		verifyEmail("nonsense").andExpect(status().isBadRequest());
		reset(second, NEW_PASSWORD).andExpect(status().isBadRequest()); // only good for this
		verifyEmail(second).andExpect(status().isNoContent());
		verifyEmail(second).andExpect(status().isBadRequest());
		call("GET", "/api/me", fresh, Map.of()).andExpect(jsonPath("$.emailVerified").value(true));
		assertThat(book(fresh)).isEqualTo(201);

		mail.clear();
		call("POST", "/api/me/verify-email", fresh, Map.of()).andExpect(status().isNoContent());
		mail.assertCount(0, NEW_EMAIL, WELCOME, "");
		call("POST", "/api/me/verify-email", null, Map.of()).andExpect(status().isUnauthorized());
	}

	@Test
	void anExpiredLinkDoesNotConfirm() throws Exception {
		db.sql("UPDATE users SET email_verified = FALSE WHERE id = ?").param(alice).update();
		call("POST", "/api/me/verify-email", token, Map.of());
		String link = linkToken(ALICE, WELCOME);
		db.sql("UPDATE account_tokens SET expires_at = now() - interval '1 second' WHERE user_id = ?").param(alice).update();
		verifyEmail(link).andExpect(status().isBadRequest());
		assertThat(book(token)).isEqualTo(403);
	}

	@Test
	void anyLinkThatArrivedConfirmsTheAddress() throws Exception {
		db.sql("UPDATE users SET email_verified = FALSE WHERE id = ?").param(alice).update();
		forgot(ALICE);
		reset(linkToken(ALICE, RESET), NEW_PASSWORD).andExpect(status().isNoContent());
		token = token(login(ALICE, NEW_PASSWORD));
		assertThat(book(token)).isEqualTo(201);

		// A mistyped address can still be corrected before it is confirmed
		db.sql("UPDATE users SET email_verified = FALSE WHERE id = ?").param(alice).update();
		changeEmail(NEW_EMAIL, NEW_PASSWORD).andExpect(status().isNoContent());
		call("GET", "/api/me", token, Map.of()).andExpect(jsonPath("$.emailVerified").value(false));
		confirmEmail(linkToken(NEW_EMAIL, CONFIRM)).andExpect(status().isNoContent());
		call("GET", "/api/me", token, Map.of()).andExpect(jsonPath("$.emailVerified").value(true));
	}

	// Staff

	@Test
	void anAdminGivesAndTakesTheStaffRole() throws Exception {
		String path = "/api/admin/users/" + alice + "/staff";
		String admin = adminToken();
		call("PUT", path, token, Map.of("staff", "true")).andExpect(status().isForbidden());
		call("GET", "/api/admin/users", token, Map.of()).andExpect(status().isForbidden());

		db.sql("UPDATE users SET email_verified = FALSE WHERE id = ?").param(alice).update();
		call("PUT", path, admin, Map.of("staff", "true")).andExpect(status().isConflict());
		db.sql("UPDATE users SET email_verified = TRUE WHERE id = ?").param(alice).update();

		call("PUT", path, admin, Map.of("staff", "true")).andExpect(status().isNoContent());
		call("GET", "/api/me", token, Map.of()).andExpect(status().isUnauthorized()); // logs in again with the new role
		call("GET", "/api/admin/users", admin, Map.of()).andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.id == " + alice + ")].role").value("STAFF")).andExpect(jsonPath("$[0].passwordHash").doesNotExist());
		token = token(login(ALICE, PASSWORD));
		call("POST", "/api/admin/tickets/verify", token, Map.of("token", "x")).andExpect(status().isBadRequest());
		call("GET", "/api/admin/bookings", token, Map.of()).andExpect(status().isForbidden());

		call("PUT", path, admin, Map.of("staff", "false")).andExpect(status().isNoContent());
		call("POST", "/api/admin/tickets/verify", token, Map.of("token", "x")).andExpect(status().isUnauthorized());
		token = token(login(ALICE, PASSWORD));
		call("POST", "/api/admin/tickets/verify", token, Map.of("token", "x")).andExpect(status().isForbidden());
	}

	@Test
	void theRoleOfAnAdminCantChange() throws Exception {
		db.sql("UPDATE users SET role = 'ADMIN' WHERE id = ?").param(bob).update();
		String admin = adminToken();
		for (String staff : new String[] { "true", "false" }) {
			call("PUT", "/api/admin/users/" + bob + "/staff", admin, Map.of("staff", staff)).andExpect(status().isConflict());
		}
		call("PUT", "/api/admin/users/0/staff", admin, Map.of("staff", "true")).andExpect(status().isNotFound());
		call("PUT", "/api/admin/users/" + bob + "/staff", admin, Map.of()).andExpect(status().isBadRequest());
	}

	@Test
	void aDeletedStaffAccountIsNotStaffAnyMore() throws Exception {
		db.sql("UPDATE users SET role = 'STAFF' WHERE id = ?").param(alice).update();
		token = token(login(ALICE, PASSWORD));
		deleteAccount(PASSWORD, "DELETE").andExpect(status().isNoContent());
		assertThat(db.sql("SELECT role FROM users WHERE id = ?").param(alice).query(String.class).single()).isEqualTo("CUSTOMER");
		call("GET", "/api/admin/users", adminToken(), Map.of()).andExpect(jsonPath("$[?(@.id == " + alice + ")]").isEmpty());
	}

	// Email

	@Test
	void emailChangesOnlyAfterTheLinkSentToTheNewAddress() throws Exception {
		changeEmail(NEW_EMAIL, "wrong-password").andExpect(status().isBadRequest());
		mail.assertCount(0, NEW_EMAIL, "", "");

		changeEmail("Acct-Test-New@test.local", PASSWORD).andExpect(status().isNoContent());
		String link = linkToken(NEW_EMAIL, CONFIRM);
		mail.await(ALICE, "Your email address is about to change", NEW_EMAIL);
		assertThat(email()).isEqualTo(ALICE);

		confirmEmail(link).andExpect(status().isNoContent());
		assertThat(email()).isEqualTo(NEW_EMAIL);
		login(NEW_EMAIL, PASSWORD).andExpect(status().isOk());
		login(ALICE, PASSWORD).andExpect(status().isUnauthorized());
		confirmEmail(link).andExpect(status().isBadRequest()); // works once
	}

	@Test
	void emailOfSomeoneElseIsRefusedEvenIfTheyRegisterLater() throws Exception {
		changeEmail("hold-bob@test.local", PASSWORD).andExpect(status().isConflict());

		changeEmail(NEW_EMAIL, PASSWORD);
		String link = linkToken(NEW_EMAIL, CONFIRM);
		register(NEW_EMAIL, PASSWORD).andExpect(status().isCreated());
		confirmEmail(link).andExpect(status().isConflict());
		assertThat(email()).isEqualTo(ALICE);
	}

	@Test
	void emailLinkExpiresAndAPasswordChangeCancelsIt() throws Exception {
		changeEmail(NEW_EMAIL, PASSWORD);
		String link = linkToken(NEW_EMAIL, CONFIRM);
		db.sql("UPDATE account_tokens SET expires_at = now() WHERE user_id = ?").param(alice).update();
		confirmEmail(link).andExpect(status().isBadRequest());

		mail.clear();
		changeEmail(NEW_EMAIL, PASSWORD);
		link = linkToken(NEW_EMAIL, CONFIRM);
		changePassword(PASSWORD, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());
		confirmEmail(link).andExpect(status().isBadRequest());
	}

	// Password

	@ParameterizedTest
	@CsvSource({
			"wrong-password, battery staple 9, battery staple 9, current password",
			"correct-horse, battery staple 9, battery staple 8, the same",
			"correct-horse, short-pw9, short-pw9, at least 10",
			"correct-horse, Password123, Password123, easy to guess",
			"correct-horse, 1212121212121, 1212121212121, easy to guess",
			"correct-horse, correct-horse, correct-horse, differs" })
	void badPasswordChangesAreRefused(String current, String next, String confirm, String reason) throws Exception {
		changePassword(current, next, confirm).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString(reason)));
		call("GET", "/api/me", token, Map.of()).andExpect(status().isOk()); // still logged in
		login(ALICE, PASSWORD).andExpect(status().isOk());
	}

	@Test
	void changingThePasswordEndsEveryLoginAndSendsAnAlert() throws Exception {
		String otherDevice = token(login(ALICE, PASSWORD));
		changePassword(PASSWORD, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

		call("GET", "/api/me", token, Map.of()).andExpect(status().isUnauthorized());
		call("GET", "/api/me", otherDevice, Map.of()).andExpect(status().isUnauthorized());
		login(ALICE, PASSWORD).andExpect(status().isUnauthorized());
		String fresh = token(login(ALICE, NEW_PASSWORD).andExpect(status().isOk()));
		call("GET", "/api/me", fresh, Map.of()).andExpect(status().isOk());
		mail.await(ALICE, CHANGED, "If it wasn't you");
	}

	@Test
	void guessingTheCurrentPasswordIsRateLimited() throws Exception {
		// 21 attempts cross at most one minute boundary, so one minute always sees more than 10
		boolean limited = false;
		for (int i = 0; i < 21 && !limited; i++) {
			limited = changePassword("wrong-password", NEW_PASSWORD, NEW_PASSWORD).andReturn().getResponse().getStatus() == 429;
		}
		assertThat(limited).isTrue();
		// The other actions that ask for the password share the limit
		deleteAccount("wrong-password", "DELETE").andExpect(status().isTooManyRequests());
		changeEmail(NEW_EMAIL, "wrong-password").andExpect(status().isTooManyRequests());
	}

	@Test
	void registrationFollowsTheSamePasswordRules() throws Exception {
		register("acct-test-1@test.local", "short-pw9").andExpect(status().isBadRequest());
		register("acct-test-1@test.local", "password123").andExpect(status().isBadRequest());
		register("acct-test-1@test.local", PASSWORD).andExpect(status().isCreated());
	}

	// Forgotten password

	@Test
	void forgotPasswordAnswersTheSameForAnyEmail() throws Exception {
		var known = forgot(ALICE).andExpect(status().isAccepted()).andReturn().getResponse();
		var unknown = forgot("acct-test-nobody@test.local").andExpect(status().isAccepted()).andReturn().getResponse();
		assertThat(known.getContentAsString()).isEqualTo(unknown.getContentAsString());

		mail.await(ALICE, RESET, "/reset-password#");
		mail.assertCount(0, "acct-test-nobody@test.local", "", "");
		forgot(ALICE); // again within a minute: the first link still works
		mail.assertCount(1, ALICE, RESET, "");
	}

	@Test
	void resetLinkIsStoredHashedAndWorksOnce() throws Exception {
		forgot(ALICE);
		String link = linkToken(ALICE, RESET);
		String stored = db.sql("SELECT token_hash FROM account_tokens WHERE user_id = ?").param(alice).query(String.class).single();
		assertThat(stored).hasSize(64).isNotEqualTo(link);
		reset(stored, NEW_PASSWORD).andExpect(status().isBadRequest());
		confirmEmail(link).andExpect(status().isBadRequest()); // only for its own purpose

		reset(link, "password123").andExpect(status().isBadRequest()); // refused, so the link isn't used up
		reset(link, PASSWORD).andExpect(status().isBadRequest());
		reset(link, NEW_PASSWORD).andExpect(status().isNoContent());
		reset(link, "another password 1").andExpect(status().isBadRequest());

		call("GET", "/api/me", token, Map.of()).andExpect(status().isUnauthorized());
		login(ALICE, NEW_PASSWORD).andExpect(status().isOk());
		mail.await(ALICE, CHANGED, "");
	}

	@Test
	void resetLinkLastsThirtyMinutes() throws Exception {
		forgot(ALICE);
		String link = linkToken(ALICE, RESET);
		Instant expires = db.sql("SELECT expires_at FROM account_tokens WHERE user_id = ?").param(alice)
			.query(java.time.OffsetDateTime.class).single().toInstant();
		assertThat(expires).isBetween(Instant.now().plusSeconds(29 * 60), Instant.now().plusSeconds(30 * 60));

		db.sql("UPDATE account_tokens SET expires_at = now() WHERE user_id = ?").param(alice).update();
		reset(link, NEW_PASSWORD).andExpect(status().isBadRequest());
		login(ALICE, PASSWORD).andExpect(status().isOk());
	}

	@Test
	void forgotPasswordIsRateLimitedPerIp() throws Exception {
		boolean limited = false;
		for (int i = 0; i < 21 && !limited; i++) {
			limited = post("/api/auth/forgot-password", null, Map.of("email", "acct-test-nobody@test.local"), "10.9.9.9")
				.andReturn().getResponse().getStatus() == 429;
		}
		assertThat(limited).isTrue();
	}

	// Logging out

	@Test
	void logOutOfAllDevicesEndsEveryLogin() throws Exception {
		String otherDevice = token(login(ALICE, PASSWORD));
		call("POST", "/api/me/logout-all", token, Map.of()).andExpect(status().isNoContent());
		call("GET", "/api/me", token, Map.of()).andExpect(status().isUnauthorized());
		call("GET", "/api/me", otherDevice, Map.of()).andExpect(status().isUnauthorized());
		login(ALICE, PASSWORD).andExpect(status().isOk());
	}

	@Test
	void tokenWithoutAVersionIsRefused() throws Exception {
		var claims = JwtClaimsSet.builder().subject(String.valueOf(alice)).claim("role", "ADMIN")
			.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600)).build();
		String old = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
		call("GET", "/api/me", old, Map.of()).andExpect(status().isUnauthorized());
	}

	// Deleting the account

	@Test
	void deletingNeedsThePasswordAndTheWordDelete() throws Exception {
		deleteAccount("wrong-password", "DELETE").andExpect(status().isBadRequest());
		deleteAccount(PASSWORD, "delete").andExpect(status().isBadRequest());
		deleteAccount(PASSWORD, "").andExpect(status().isBadRequest());
		assertThat(email()).isEqualTo(ALICE);

		db.sql("UPDATE users SET role = 'ADMIN' WHERE id = ?").param(alice).update();
		deleteAccount(PASSWORD, "DELETE").andExpect(status().isConflict());
	}

	@Test
	void deletingKeepsPaidBookingsWithoutAnythingPersonal() throws Exception {
		aliceHoldsTwoSeats();
		checkout(alice);
		webhook(COMPLETED).andExpect(status().isOk());
		long paid = booking;
		aliceHolds(seats.get(4));
		long held = booking;
		call("PUT", "/api/me", token, Map.of("name", "Alice", "phone", "20000000"));
		insertRequest("PENDING");
		long approved = insertRequest("APPROVED");

		deleteAccount(PASSWORD, "DELETE").andExpect(status().isNoContent());

		var row = db.sql("SELECT * FROM users WHERE id = ?").param(alice).query().singleRow();
		// Random: anyone could register a predictable address first, and then this account could never be deleted
		assertThat((String) row.get("email")).matches("deleted-[0-9a-f-]{36}@deleted\\.invalid");
		assertThat(row).containsEntry("name", null).containsEntry("phone", null);
		assertThat(bookingStatus(paid)).isEqualTo("PAID");
		assertThat(seatStatus(0)).isEqualTo("BOOKED");
		// The unpaid hold is gone and its seat is free
		assertThat(db.sql("SELECT count(*) FROM bookings WHERE id = ?").param(held).query(Long.class).single()).isZero();
		assertThat(seatStatus(4)).isEqualTo("FREE");
		assertThat(db.sql("SELECT id, message FROM hall_requests WHERE user_id = ?").param(alice).query().listOfRows())
			.singleElement().satisfies(request -> assertThat(request).containsEntry("id", approved).containsEntry("message", null));

		call("GET", "/api/me", token, Map.of()).andExpect(status().isUnauthorized());
		login(ALICE, PASSWORD).andExpect(status().isUnauthorized());
		login((String) row.get("email"), "deleted").andExpect(status().isUnauthorized());
	}

	@Test
	void paymentThatArrivesAfterDeletingIsRefunded() throws Exception {
		aliceHoldsTwoSeats();
		checkout(alice);
		deleteAccount(PASSWORD, "DELETE").andExpect(status().isNoContent());
		assertThat(seatStatus(0)).isEqualTo("FREE");

		webhook(COMPLETED).andExpect(status().isOk());
		assertThat(bookingStatus(booking)).isEqualTo("REFUNDED");
		verify(stripe).refund(booking, "pi_test");
		String address = db.sql("SELECT email FROM users WHERE id = ?").param(alice).query(String.class).single();
		mail.assertCount(0, address, "", "");
	}

	private long insertRequest(String status) {
		return insert("INSERT INTO hall_requests (user_id, hall_id, starts_at, ends_at, guest_count, message, status) VALUES (%d, %d, now() + interval '9 days', now() + interval '10 days', 5, 'my birthday', '%s')"
			.formatted(alice, hall, status));
	}

	private String email() {
		return db.sql("SELECT email FROM users WHERE id = ?").param(alice).query(String.class).single();
	}

	/** The secret part of the link in the latest email with this subject. */
	private String linkToken(String to, String subject) {
		var link = Pattern.compile("#([\\w-]+)").matcher(mail.await(to, subject, "#").text());
		assertThat(link.find()).isTrue();
		return link.group(1);
	}

	private ResultActions verifyEmail(String link) throws Exception {
		return call("POST", "/api/auth/verify-email", null, Map.of("token", link));
	}

	/** Tries to hold a seat, and lets it go again. */
	private int book(String token) throws Exception {
		var answer = mvc.perform(request(HttpMethod.POST, "/api/showtimes/" + showtime + "/holds").header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON).content("{\"seatIds\":[" + seats.get(0) + "]}")).andReturn().getResponse().getStatus();
		db.sql("DELETE FROM bookings WHERE showtime_id = ?").param(showtime).update();
		return answer;
	}

	private String adminToken() throws Exception {
		db.sql("INSERT INTO users (email, password_hash, role) VALUES ('acct-test-admin@test.local', ?, 'ADMIN') ON CONFLICT DO NOTHING")
			.param(passwordEncoder.encode(PASSWORD)).update();
		return token(login("acct-test-admin@test.local", PASSWORD));
	}

	private ResultActions changeEmail(String newEmail, String password) throws Exception {
		return call("POST", "/api/me/email", token, Map.of("newEmail", newEmail, "currentPassword", password));
	}

	private ResultActions confirmEmail(String link) throws Exception {
		return call("POST", "/api/auth/confirm-email", null, Map.of("token", link));
	}

	private ResultActions changePassword(String current, String next, String confirm) throws Exception {
		return call("POST", "/api/me/password", token, Map.of("currentPassword", current, "newPassword", next, "confirmPassword", confirm));
	}

	private ResultActions forgot(String email) throws Exception {
		return call("POST", "/api/auth/forgot-password", null, Map.of("email", email)).andExpect(content().string(""));
	}

	private ResultActions reset(String link, String password) throws Exception {
		return call("POST", "/api/auth/reset-password", null, Map.of("token", link, "newPassword", password, "confirmPassword", password));
	}

	private ResultActions deleteAccount(String password, String confirmation) throws Exception {
		return call("POST", "/api/me/delete", token, Map.of("currentPassword", password, "confirmation", confirmation));
	}

	private ResultActions login(String email, String password) throws Exception {
		return call("POST", "/api/auth/login", null, Map.of("email", email, "password", password));
	}

	private ResultActions register(String email, String password) throws Exception {
		return call("POST", "/api/auth/register", null, Map.of("email", email, "password", password));
	}

	/** A new IP each time, so only the tests about the limits reach them. */
	private ResultActions call(String method, String path, String token, Map<String, String> body) throws Exception {
		return send(method, path, token, body, "10.2." + ++ips / 250 + "." + ips % 250);
	}

	private ResultActions post(String path, String token, Map<String, String> body, String ip) throws Exception {
		return send("POST", path, token, body, ip);
	}

	private ResultActions send(String method, String path, String token, Map<String, String> body, String ip) throws Exception {
		var request = request(HttpMethod.valueOf(method), path).with(sent -> {
			sent.setRemoteAddr(ip);
			return sent;
		});
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(JsonPath.parse(body).jsonString()));
	}

	private static String token(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.token");
	}

}
