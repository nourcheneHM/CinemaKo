package com.cinema.booking;

import java.net.URI;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** With a real server, because MockMvc has no WebSockets. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LiveSeatsTests extends BookingTestBase {

	@LocalServerPort int port;
	@Value("${app.frontend-url}") String frontendUrl;
	@Autowired HoldService holds;

	/** What one visitor's browser receives. */
	static class Viewer extends TextWebSocketHandler implements AutoCloseable {

		final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
		final BlockingQueue<CloseStatus> closed = new LinkedBlockingQueue<>();
		WebSocketSession session;

		@Override
		protected void handleTextMessage(WebSocketSession session, TextMessage message) {
			messages.add(message.getPayload());
		}

		@Override
		public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
			closed.add(status);
		}

		/** The next message must be exactly this: nothing else was sent in between. */
		void sees(int viewers, List<Long> held, List<Long> booked) throws Exception {
			String message = messages.poll(5, TimeUnit.SECONDS);
			assertThat(message).as("a message within 5 seconds").isNotNull();
			assertThat(JsonPath.<Integer>read(message, "$.viewers")).isEqualTo(viewers);
			assertThat(ids(message, "$.held")).containsExactlyInAnyOrderElementsOf(held);
			assertThat(ids(message, "$.booked")).containsExactlyInAnyOrderElementsOf(booked);
		}

		private static List<Long> ids(String message, String path) {
			return JsonPath.<List<Number>>read(message, path).stream().map(Number::longValue).toList();
		}

		@Override
		public void close() throws Exception {
			session.close();
		}

	}

	private Viewer watch(Object showtimeId, String origin) throws Exception {
		var viewer = new Viewer();
		var headers = new WebSocketHttpHeaders();
		headers.setOrigin(origin);
		viewer.session = new StandardWebSocketClient()
			.execute(viewer, headers, URI.create("ws://localhost:" + port + "/api/showtimes/" + showtimeId + "/live")).get(5, TimeUnit.SECONDS);
		return viewer;
	}

	private Viewer watch() throws Exception {
		return watch(showtime, frontendUrl);
	}

	@Test
	void everyoneSeesSeatsBeingHeldReleasedAndPaid() throws Exception {
		try (var viewer = watch()) {
			viewer.sees(1, List.of(), List.of());

			aliceHoldsTwoSeats();
			var two = List.of(seats.get(0), seats.get(1));
			viewer.sees(1, two, List.of());

			mvc.perform(delete("/api/showtimes/" + showtime + "/holds/" + booking).with(user(alice))).andExpect(status().isNoContent());
			viewer.sees(1, List.of(), List.of());

			aliceHoldsTwoSeats();
			viewer.sees(1, two, List.of());
			checkout(alice).andExpect(status().isOk());
			webhook(COMPLETED).andExpect(status().isOk());
			viewer.sees(1, List.of(), two);
		}
	}

	@Test
	void expiredHoldsAreFreeAgainForEveryone() throws Exception {
		try (var viewer = watch()) {
			viewer.sees(1, List.of(), List.of());
			aliceHoldsTwoSeats();
			viewer.sees(1, List.of(seats.get(0), seats.get(1)), List.of());
			expire(booking);
			holds.releaseExpired();
			viewer.sees(1, List.of(), List.of());
		}
	}

	@Test
	void aRefusedHoldTellsNobody() throws Exception {
		aliceHoldsTwoSeats();
		var two = List.of(seats.get(0), seats.get(1));
		try (var viewer = watch()) {
			viewer.sees(1, two, List.of());
			hold(bob, seats.get(1)).andExpect(status().isConflict());
			hold(bob, seats.get(5)).andExpect(status().isCreated());
			viewer.sees(1, List.of(seats.get(0), seats.get(1), seats.get(5)), List.of());
		}
	}

	@Test
	void countsThePeopleViewingThisShowing() throws Exception {
		try (var first = watch()) {
			first.sees(1, List.of(), List.of());
			try (var second = watch()) {
				second.sees(2, List.of(), List.of());
				first.sees(2, List.of(), List.of());
			}
			first.sees(1, List.of(), List.of());
		}
	}

	@Test
	void closesForShowtimesThatDoNotExist() throws Exception {
		assertThat(watch(0, frontendUrl).closed.poll(5, TimeUnit.SECONDS)).isEqualTo(CloseStatus.POLICY_VIOLATION);
		assertThat(watch("x", frontendUrl).closed.poll(5, TimeUnit.SECONDS)).isEqualTo(CloseStatus.POLICY_VIOLATION);
	}

	@Test
	void otherWebsitesCannotConnect() {
		assertThatThrownBy(() -> watch(showtime, "https://evil.example")).isInstanceOf(ExecutionException.class);
	}

}
