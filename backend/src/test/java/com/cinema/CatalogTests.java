package com.cinema;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CatalogTests {

	private static final Instant NOON = Instant.now().plus(30, ChronoUnit.DAYS).truncatedTo(ChronoUnit.DAYS)
		.plus(12, ChronoUnit.HOURS);

	@Autowired MockMvc mvc;
	@Autowired JdbcClient db;

	long hall;
	long movie;

	@BeforeEach
	void createFixtures() throws Exception {
		hall = db.sql("INSERT INTO halls (name) VALUES ('catalog-test-hall') RETURNING id").query(Long.class).single();
		movie = id(admin(HttpMethod.POST, "/movies", movieJson(120)).andExpect(status().isCreated()));
	}

	@Test
	void adminRoutesRejectCustomersAndGuests() throws Exception {
		String[][] routes = { { "GET", "/movies" }, { "POST", "/movies" }, { "PUT", "/movies/1" }, { "DELETE", "/movies/1" },
				{ "GET", "/showtimes" }, { "POST", "/showtimes" }, { "PUT", "/showtimes/1" }, { "DELETE", "/showtimes/1" },
				{ "GET", "/events" }, { "POST", "/events" }, { "PUT", "/events/1" }, { "DELETE", "/events/1" },
				{ "GET", "/hall-requests" }, { "POST", "/hall-requests/1/approve" }, { "POST", "/hall-requests/1/reject" },
				{ "POST", "/hall-requests/1/cancel" }, { "GET", "/schedule?from=2026-12-14T00:00:00Z&to=2026-12-21T00:00:00Z" },
				{ "POST", "/tickets/verify" } };
		for (String[] route : routes) {
			var method = HttpMethod.valueOf(route[0]);
			mvc.perform(request(method, "/api/admin" + route[1])).andExpect(status().isUnauthorized());
			mvc.perform(request(method, "/api/admin" + route[1]).with(user("CUSTOMER"))).andExpect(status().isForbidden());
		}
	}

	@Test
	void adminManagesMoviesAndEveryoneCanReadThem() throws Exception {
		mvc.perform(get("/api/movies")).andExpect(status().isOk()).andExpect(jsonPath("$[*].id").value(hasItem((int) movie)));
		admin(HttpMethod.PUT, "/movies/" + movie, movieJson(95)).andExpect(status().isOk());
		mvc.perform(get("/api/movies/" + movie)).andExpect(jsonPath("$.durationMinutes").value(95));
		admin(HttpMethod.DELETE, "/movies/" + movie, "").andExpect(status().isNoContent());
		mvc.perform(get("/api/movies/" + movie)).andExpect(status().isNotFound());
		mvc.perform(get("/api/movies/" + movie + "/showtimes")).andExpect(status().isNotFound());
	}

	@Test
	void rejectsInvalidMovies() throws Exception {
		admin(HttpMethod.POST, "/movies", movieJson(0)).andExpect(status().isBadRequest());
		admin(HttpMethod.POST, "/movies", movieJson(90).replace("https://", "javascript:")).andExpect(status().isBadRequest());
	}

	@Test
	void filmsHaveMoodsForTheFilter() throws Exception {
		mvc.perform(get("/api/movies/" + movie)).andExpect(jsonPath("$.moods", hasSize(0)));
		String json = movieJson(90).replace("}", ",\"moods\":[\"LAUGH\",\"FAMILY\"]}");
		admin(HttpMethod.PUT, "/movies/" + movie, json).andExpect(status().isOk());
		mvc.perform(get("/api/movies")).andExpect(jsonPath("$[?(@.id == " + movie + ")].moods[*]").value(containsInAnyOrder("LAUGH", "FAMILY")));
		// Only the moods that the filter knows
		admin(HttpMethod.PUT, "/movies/" + movie, json.replace("LAUGH", "SLEEPY")).andExpect(status().isBadRequest());
		admin(HttpMethod.PUT, "/movies/" + movie, json.replace("\"LAUGH\"", "null")).andExpect(status().isBadRequest());
		admin(HttpMethod.PUT, "/movies/" + movie, movieJson(90)).andExpect(jsonPath("$.moods", hasSize(0)));
	}

	@Test
	void rejectsOverlappingShowtimesInTheSameHall() throws Exception {
		createShowtime(hall, NOON).andExpect(status().isCreated());
		createShowtime(hall, NOON.plus(119, ChronoUnit.MINUTES)).andExpect(status().isConflict());
	}

	@Test
	void rejectsShowtimeEndingDuringTheNextOne() throws Exception {
		createShowtime(hall, NOON).andExpect(status().isCreated());
		createShowtime(hall, NOON.minus(119, ChronoUnit.MINUTES)).andExpect(status().isConflict());
	}

	@Test
	void allowsBackToBackShowtimesAndOtherHalls() throws Exception {
		long first = id(createShowtime(hall, NOON).andExpect(status().isCreated()));
		createShowtime(hall, NOON.plus(120, ChronoUnit.MINUTES)).andExpect(status().isCreated());
		long otherHall = db.sql("INSERT INTO halls (name) VALUES ('catalog-test-hall-2') RETURNING id").query(Long.class).single();
		createShowtime(otherHall, NOON).andExpect(status().isCreated());

		// A showtime doesn't overlap itself
		admin(HttpMethod.PUT, "/showtimes/" + first, showtimeJson(hall, NOON.minus(10, ChronoUnit.MINUTES))).andExpect(status().isOk());
		mvc.perform(get("/api/movies/" + movie + "/showtimes")).andExpect(jsonPath("$", hasSize(3)));
		// Still scheduled
		admin(HttpMethod.DELETE, "/movies/" + movie, "").andExpect(status().isConflict());
	}

	@Test
	void rejectsLongerMovieThatWouldOverlapTheNextShowtime() throws Exception {
		createShowtime(hall, NOON).andExpect(status().isCreated());
		createShowtime(hall, NOON.plus(120, ChronoUnit.MINUTES)).andExpect(status().isCreated());
		admin(HttpMethod.PUT, "/movies/" + movie, movieJson(121)).andExpect(status().isConflict());
	}

	@Test
	void hallCannotChangeOnceSeatsAreTaken() throws Exception {
		long showtime = id(createShowtime(hall, NOON));
		long seat = db.sql("INSERT INTO seats (hall_id, row_label, number, type, x, y, z) VALUES (?, 'A', 1, 'STANDARD', 0, 0, 5) RETURNING id")
			.param(hall).query(Long.class).single();
		long booking = db.sql("INSERT INTO bookings (user_id, showtime_id, status, total) VALUES (?, ?, 'PAID', 10) RETURNING id")
			.params(adminId(), showtime).query(Long.class).single();
		db.sql("INSERT INTO booking_seats VALUES (?, ?, ?, 10)").params(booking, showtime, seat).update();

		long otherHall = db.sql("SELECT min(id) FROM halls").query(Long.class).single();
		admin(HttpMethod.PUT, "/showtimes/" + showtime, showtimeJson(otherHall, NOON)).andExpect(status().isConflict());
	}

	@Test
	void adminManagesEvents() throws Exception {
		String json = "{\"title\":\"Quiz night\",\"description\":\"Film trivia\",\"startsAt\":\"" + NOON + "\"}";
		long event = id(admin(HttpMethod.POST, "/events", json).andExpect(status().isCreated()));
		mvc.perform(get("/api/events")).andExpect(jsonPath("$[*].id").value(hasItem((int) event)));
		admin(HttpMethod.PUT, "/events/" + event, json.replace("Quiz", "Jazz")).andExpect(jsonPath("$.title").value("Jazz night"));
		admin(HttpMethod.DELETE, "/events/" + event, "").andExpect(status().isNoContent());
		mvc.perform(get("/api/events")).andExpect(jsonPath("$[*].id").value(not(hasItem((int) event))));
	}

	@Test
	void anEventInAHallSellsSeatsAndReservesTheHall() throws Exception {
		String json = eventJson(hall, NOON, "\"durationMinutes\":120,\"basePrice\":15");
		admin(HttpMethod.POST, "/events", eventJson(hall, NOON, "\"durationMinutes\":120")).andExpect(status().isBadRequest());
		var created = admin(HttpMethod.POST, "/events", json).andExpect(status().isCreated())
			.andExpect(jsonPath("$.basePrice").value(15));
		long event = id(created);
		String body = created.andReturn().getResponse().getContentAsString();
		int eventMovie = JsonPath.read(body, "$.movieId");
		int showtime = JsonPath.read(body, "$.showtimeId");

		// Bookable like a film, but not listed as one
		mvc.perform(get("/api/movies/" + eventMovie + "/showtimes")).andExpect(jsonPath("$[0].id").value(showtime));
		mvc.perform(get("/api/movies/" + eventMovie)).andExpect(jsonPath("$.eventId").value(event));
		mvc.perform(get("/api/movies")).andExpect(jsonPath("$[*].id").value(not(hasItem(eventMovie))));
		mvc.perform(get("/api/showtimes")).andExpect(jsonPath("$[*].id").value(not(hasItem(showtime))));
		admin(HttpMethod.GET, "/showtimes", "").andExpect(jsonPath("$[*].id").value(not(hasItem(showtime))));
		// and only changed as an event
		admin(HttpMethod.PUT, "/movies/" + eventMovie, movieJson(90)).andExpect(status().isNotFound());
		admin(HttpMethod.DELETE, "/movies/" + eventMovie, "").andExpect(status().isNotFound());
		admin(HttpMethod.PUT, "/showtimes/" + showtime, showtimeJson(hall, NOON)).andExpect(status().isNotFound());
		admin(HttpMethod.DELETE, "/showtimes/" + showtime, "").andExpect(status().isNotFound());
		admin(HttpMethod.POST, "/showtimes", showtimeJson(hall, NOON).replace(":" + movie, ":" + eventMovie)).andExpect(status().isBadRequest());

		// The hall is taken, also after the event has moved
		admin(HttpMethod.PUT, "/events/" + event, json.replace(NOON.toString(), NOON.plus(5, ChronoUnit.HOURS).toString()))
			.andExpect(status().isOk()).andExpect(jsonPath("$.showtimeId").value(showtime));
		createShowtime(hall, NOON).andExpect(status().isCreated());
		createShowtime(hall, NOON.plus(6, ChronoUnit.HOURS)).andExpect(status().isConflict());
	}

	@Test
	void anEventWithBookingsStaysAndOneWithoutCanLeaveTheHall() throws Exception {
		String json = eventJson(hall, NOON, "\"durationMinutes\":120,\"basePrice\":15");
		var created = admin(HttpMethod.POST, "/events", json);
		long event = id(created);
		admin(HttpMethod.PUT, "/events/" + event, eventJson(null, NOON, "\"durationMinutes\":null")).andExpect(status().isOk())
			.andExpect(jsonPath("$.showtimeId").isEmpty());
		createShowtime(hall, NOON).andExpect(status().isCreated());

		long other = id(admin(HttpMethod.POST, "/events", eventJson(hall, NOON.plus(1, ChronoUnit.DAYS), "\"durationMinutes\":60,\"basePrice\":15")));
		db.sql("""
				INSERT INTO bookings (user_id, showtime_id, status, total)
				SELECT ?, s.id, 'PAID', 15 FROM showtimes s JOIN movies m ON m.id = s.movie_id WHERE m.event_id = ?
				""").params(adminId(), other).update();
		admin(HttpMethod.DELETE, "/events/" + other, "").andExpect(status().isConflict());
	}

	@Test
	void customerRequestsAHallAndAdminDecidesOnce() throws Exception {
		String json = "{\"hallId\":%d,\"startsAt\":\"%s\",\"endsAt\":\"%s\",\"guestCount\":20}";
		String valid = json.formatted(hall, NOON, NOON.plus(3, ChronoUnit.HOURS));
		var url = "/api/hall-requests";
		mvc.perform(request(HttpMethod.POST, url).contentType(MediaType.APPLICATION_JSON).content(valid))
			.andExpect(status().isUnauthorized());
		mvc.perform(request(HttpMethod.POST, url).with(user("CUSTOMER")).contentType(MediaType.APPLICATION_JSON)
			.content(json.formatted(hall, NOON, NOON))).andExpect(status().isBadRequest());
		long id = id(mvc.perform(request(HttpMethod.POST, url).with(user("CUSTOMER"))
			.contentType(MediaType.APPLICATION_JSON).content(valid)).andExpect(status().isCreated()));

		admin(HttpMethod.POST, "/hall-requests/" + id + "/approve", "").andExpect(status().isNoContent());
		admin(HttpMethod.POST, "/hall-requests/" + id + "/reject", "").andExpect(status().isConflict());
		admin(HttpMethod.GET, "/hall-requests", "").andExpect(jsonPath("$[0].id").value(id))
			.andExpect(jsonPath("$[0].status").value("APPROVED"));
	}

	@Test
	void approvedHallRequestBlocksTheHall() throws Exception {
		long approved = requestHall(NOON, NOON.plus(3, ChronoUnit.HOURS));
		createShowtime(hall, NOON.plus(6, ChronoUnit.HOURS)).andExpect(status().isCreated());
		admin(HttpMethod.POST, "/hall-requests/" + approved + "/approve", "").andExpect(status().isNoContent());

		// Showtimes last 2 hours: right after the request is fine, running into it is not
		createShowtime(hall, NOON.plus(3, ChronoUnit.HOURS)).andExpect(status().isCreated());
		createShowtime(hall, NOON.minus(119, ChronoUnit.MINUTES)).andExpect(status().isConflict());
	}

	@Test
	void showtimeCannotStartDuringAnApprovedHallRequest() throws Exception {
		long approved = requestHall(NOON, NOON.plus(3, ChronoUnit.HOURS));
		admin(HttpMethod.POST, "/hall-requests/" + approved + "/approve", "").andExpect(status().isNoContent());
		createShowtime(hall, NOON.plus(179, ChronoUnit.MINUTES)).andExpect(status().isConflict());
	}

	@Test
	void hallRequestOverlappingAnotherApprovalIsRefused() throws Exception {
		long first = requestHall(NOON, NOON.plus(3, ChronoUnit.HOURS));
		long overlapping = requestHall(NOON.plus(2, ChronoUnit.HOURS), NOON.plus(5, ChronoUnit.HOURS));
		admin(HttpMethod.POST, "/hall-requests/" + first + "/approve", "").andExpect(status().isNoContent());
		admin(HttpMethod.POST, "/hall-requests/" + overlapping + "/approve", "").andExpect(status().isConflict());
	}

	@Test
	void hallRequestOverlappingAShowtimeIsRefused() throws Exception {
		createShowtime(hall, NOON).andExpect(status().isCreated());
		long request = requestHall(NOON.plus(1, ChronoUnit.HOURS), NOON.plus(4, ChronoUnit.HOURS));
		admin(HttpMethod.POST, "/hall-requests/" + request + "/approve", "").andExpect(status().isConflict());
	}

	@Test
	void everyoneCanReadTheWholeProgramme() throws Exception {
		createShowtime(hall, NOON).andExpect(status().isCreated());
		mvc.perform(get("/api/showtimes")).andExpect(status().isOk())
			.andExpect(jsonPath("$[*].movieId").value(hasItem((int) movie)));
	}

	@Test
	void everyoneCanListHallsWithCapacity() throws Exception {
		mvc.perform(get("/api/halls")).andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.name == 'Grand Hall')].capacity").value(140))
			.andExpect(jsonPath("$[?(@.name == 'catalog-test-hall')].capacity").value(0));
	}

	private static String eventJson(Long hallId, Instant startsAt, String more) {
		return "{\"title\":\"Quiz night\",\"description\":\"Film trivia\",\"hallId\":%s,\"startsAt\":\"%s\",%s}".formatted(hallId, startsAt, more);
	}

	private long requestHall(Instant from, Instant to) throws Exception {
		return id(mvc.perform(request(HttpMethod.POST, "/api/hall-requests").with(user("CUSTOMER"))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"hallId\":%d,\"startsAt\":\"%s\",\"endsAt\":\"%s\",\"guestCount\":20}".formatted(hall, from, to)))
			.andExpect(status().isCreated()));
	}

	private ResultActions admin(HttpMethod method, String path, String body) throws Exception {
		return mvc.perform(request(method, "/api/admin" + path).with(user("ADMIN"))
			.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions createShowtime(long hallId, Instant startsAt) throws Exception {
		return admin(HttpMethod.POST, "/showtimes", showtimeJson(hallId, startsAt));
	}

	private String showtimeJson(long hallId, Instant startsAt) {
		return "{\"movieId\":%d,\"hallId\":%d,\"startsAt\":\"%s\",\"basePrice\":9.50}".formatted(movie, hallId, startsAt);
	}

	private static String movieJson(int minutes) {
		return "{\"title\":\"T\",\"description\":\"D\",\"genre\":\"G\",\"durationMinutes\":%d,\"trailerUrl\":\"https://example.com/t\"}"
			.formatted(minutes);
	}

	private RequestPostProcessor user(String role) {
		return jwt().jwt(token -> token.subject(String.valueOf(adminId())))
			.authorities(new SimpleGrantedAuthority("ROLE_" + role));
	}

	/** Any real user id will do, the role comes from the token. */
	private long adminId() {
		return db.sql("SELECT min(id) FROM users").query(Long.class).single();
	}

	private static long id(ResultActions result) throws Exception {
		return JsonPath.<Integer>read(result.andReturn().getResponse().getContentAsString(), "$.id");
	}

}
