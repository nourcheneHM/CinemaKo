package com.cinema;

import java.time.Duration;
import java.time.Instant;

import com.cinema.auth.AuthRateLimiter;
import com.cinema.auth.User;
import com.cinema.auth.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Uses the dev database; @Transactional rolls every test back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthTests {

	private static final String PASSWORD = "correct-horse";

	private int registrations;

	@Value("${app.frontend-url}") String frontendUrl;
	@Autowired MockMvc mvc;
	@Autowired UserRepository users;
	@Autowired PasswordEncoder passwordEncoder;
	@Autowired JwtEncoder jwtEncoder;
	@Autowired JwtDecoder jwtDecoder;
	@Autowired AuthRateLimiter rateLimiter;

	@BeforeEach
	void newMinuteForTheLimits() {
		ReflectionTestUtils.setField(rateLimiter, "currentMinute", 0L);
	}

	@Test
	void registerCreatesCustomerWithBcryptHashAndOneHourToken() throws Exception {
		String token = token(register("New@Test.local", PASSWORD).andExpect(status().isCreated()));

		User user = users.findByEmail("new@test.local").orElseThrow();
		assertThat(user.getRole()).isEqualTo(User.Role.CUSTOMER);
		assertThat(user.getPasswordHash()).startsWith("$2").doesNotContain(PASSWORD);

		var jwt = jwtDecoder.decode(token);
		assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
		assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(60));
	}

	@Test
	void registerIgnoresRoleSentByClient() throws Exception {
		mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"sneaky@test.local\",\"password\":\"" + PASSWORD + "\",\"role\":\"ADMIN\"}"));
		assertThat(users.findByEmail("sneaky@test.local"))
			.hasValueSatisfying(user -> assertThat(user.getRole()).isEqualTo(User.Role.CUSTOMER));
	}

	@Test
	void registerRejectsDuplicateEmailInAnyCase() throws Exception {
		register("dup@test.local", PASSWORD).andExpect(status().isCreated());
		register("DUP@test.local", PASSWORD).andExpect(status().isConflict());
	}

	@Test
	void registerRejectsInvalidInput() throws Exception {
		register("not-an-email", PASSWORD).andExpect(status().isBadRequest());
		register("short@test.local", "short").andExpect(status().isBadRequest());
		register("long@test.local", "é".repeat(40)).andExpect(status().isBadRequest());
	}

	@Test
	void loginChecksPassword() throws Exception {
		register("login@test.local", PASSWORD);
		login("login@test.local", PASSWORD, "10.0.0.1").andExpect(status().isOk());
		login("login@test.local", "wrong-password", "10.0.0.1").andExpect(status().isUnauthorized());
		login("nobody@test.local", PASSWORD, "10.0.0.1").andExpect(status().isUnauthorized());
	}

	@Test
	void loginIsRateLimitedPerIp() throws Exception {
		// 21 attempts cross at most one minute boundary, so one minute always sees more than 10
		boolean limited = false;
		for (int i = 0; i < 21 && !limited; i++) {
			limited = login("nobody" + i + "@test.local", PASSWORD, "10.0.0.2").andReturn().getResponse().getStatus() == 429;
		}
		assertThat(limited).isTrue();
		login("nobody@test.local", PASSWORD, "10.0.0.3").andExpect(status().isUnauthorized());
	}

	@Test
	void loginIsRateLimitedPerAccountFromAnyIp() throws Exception {
		register("target@test.local", PASSWORD);
		boolean limited = false;
		for (int i = 0; i < 21 && !limited; i++) {
			limited = login("Target@test.local", "wrong-password", "10.0.1." + i).andReturn().getResponse().getStatus() == 429;
		}
		assertThat(limited).isTrue();
		login("other@test.local", PASSWORD, "10.0.1.50").andExpect(status().isUnauthorized());
	}

	@Test
	void hugeRequestsAreRefusedBeforeAnythingReadsThem() throws Exception {
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(new byte[256 * 1024 + 1]))
			.andExpect(status().isContentTooLarge()).andExpect(jsonPath("$.detail").value("This request is too large"));
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(new byte[256 * 1024]))
			.andExpect(status().isBadRequest());
		mvc.perform(credentials(post("/api/auth/login"), "a@test.local", PASSWORD).header("Transfer-Encoding", "chunked"))
			.andExpect(status().isLengthRequired());
	}

	@Test
	void answersOfTheApiMayNotLoadAnything() throws Exception {
		mvc.perform(get("/api/movies")).andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
			.andExpect(header().string("X-Content-Type-Options", "nosniff"));
	}

	@Test
	void staffCanOnlyScan() throws Exception {
		users.saveAndFlush(new User("usher@test.local", passwordEncoder.encode(PASSWORD), User.Role.STAFF));
		String staff = token(login("usher@test.local", PASSWORD, "10.0.0.6"));
		// 400: allowed in, but there is nothing to scan
		for (String path : new String[] { "/api/admin/tickets/verify", "/api/admin/snacks/pickup" }) {
			mvc.perform(withToken(post(path), staff).contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"x\",\"code\":\"x\"}"))
				.andExpect(status().isBadRequest());
		}
		for (String path : new String[] { "dashboard", "analytics", "schedule", "movies", "showtimes", "events", "snacks", "reviews",
				"hall-requests", "bookings", "promo-codes", "users" }) {
			mvc.perform(withToken(get("/api/admin/" + path), staff)).andExpect(status().isForbidden());
		}
		for (String path : new String[] { "movies", "snacks", "promo-codes", "hall-requests/1/approve" }) {
			mvc.perform(withToken(post("/api/admin/" + path), staff)).andExpect(status().isForbidden());
		}
		mvc.perform(withToken(put("/api/admin/users/1/staff"), staff)).andExpect(status().isForbidden());
	}

	@Test
	void registrationIsRateLimitedPerIpAndSeparatelyFromLogin() throws Exception {
		boolean limited = false;
		for (int i = 0; i < 21 && !limited; i++) {
			limited = register("flood" + i + "@test.local", "long-enough", "10.0.0.4").andReturn().getResponse().getStatus() == 429;
		}
		assertThat(limited).isTrue();
		register("someone@test.local", PASSWORD, "10.0.0.5").andExpect(status().isCreated());
		login("nobody@test.local", PASSWORD, "10.0.0.4").andExpect(status().isUnauthorized());
	}

	@Test
	void adminRoutesNeedAdminRole() throws Exception {
		mvc.perform(get("/api/admin/movies")).andExpect(status().isUnauthorized());

		String customer = token(register("customer@test.local", PASSWORD));
		mvc.perform(withToken(get("/api/admin/movies"), customer)).andExpect(status().isForbidden());
		mvc.perform(withToken(post("/api/admin/movies"), customer)).andExpect(status().isForbidden());

		users.saveAndFlush(new User("boss@test.local", passwordEncoder.encode(PASSWORD), User.Role.ADMIN));
		String admin = token(login("boss@test.local", PASSWORD, "10.0.0.4"));
		mvc.perform(withToken(get("/api/admin/movies"), admin)).andExpect(status().isOk());
	}

	@Test
	void expiredTokenIsRejected() throws Exception {
		Instant now = Instant.now();
		var claims = JwtClaimsSet.builder().subject("1").claim("role", "ADMIN")
			.issuedAt(now.minusSeconds(3900)).expiresAt(now.minusSeconds(300)).build();
		String expired = jwtEncoder
			.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
		mvc.perform(withToken(get("/api/admin/movies"), expired)).andExpect(status().isUnauthorized());
	}

	@Test
	void onlyCatalogReadsArePublic() throws Exception {
		for (String path : new String[] { "/api/movies", "/api/showtimes", "/api/events" }) {
			mvc.perform(get(path)).andExpect(result ->
				assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
			mvc.perform(post(path)).andExpect(status().isUnauthorized());
		}
		mvc.perform(get("/api/bookings")).andExpect(status().isUnauthorized());
	}

	@Test
	void corsAllowsOnlyTheFrontend() throws Exception {
		mvc.perform(preflight(frontendUrl)).andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", frontendUrl));
		mvc.perform(preflight("http://evil.example")).andExpect(status().isForbidden());
	}

	/** A new IP each time, so the other tests never reach the limit. */
	private ResultActions register(String email, String password) throws Exception {
		return register(email, password, "10.1.0." + ++registrations);
	}

	private ResultActions register(String email, String password, String ip) throws Exception {
		return mvc.perform(credentials(post("/api/auth/register"), email, password).with(request -> {
			request.setRemoteAddr(ip);
			return request;
		}));
	}

	private ResultActions login(String email, String password, String ip) throws Exception {
		return mvc.perform(credentials(post("/api/auth/login"), email, password).with(request -> {
			request.setRemoteAddr(ip);
			return request;
		}));
	}

	private static MockHttpServletRequestBuilder credentials(MockHttpServletRequestBuilder request, String email,
			String password) {
		return request.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
	}

	private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request, String token) {
		return request.header("Authorization", "Bearer " + token);
	}

	private static MockHttpServletRequestBuilder preflight(String origin) {
		return options("/api/auth/login").header("Origin", origin).header("Access-Control-Request-Method", "POST");
	}

	private static String token(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.token");
	}

}
