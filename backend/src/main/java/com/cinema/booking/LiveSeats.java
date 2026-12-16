package com.cinema.booking;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import com.cinema.booking.BookingRepository.TakenSeat;
import com.cinema.catalog.ShowtimeRepository;
import jakarta.websocket.Session;
import tools.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.adapter.standard.StandardWebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Tells everyone who is looking at a showtime which seats are taken and how many are looking. Everything sent is as
 * public as GET /api/showtimes/{id}/seats. Every message is the whole state, so a lost one does no harm.
 */
// shortcut: knows only the people connected to this process; share the events (Postgres NOTIFY) when there are several
@Component
class LiveSeats extends TextWebSocketHandler {

	record Snapshot(int viewers, List<Long> held, List<Long> booked) {
	}

	private static final int MAX_VIEWERS = 1000; // per showtime; everyone else still gets the seats by polling
	private static final long SILENCE_MS = 70_000; // two missed answers to our pings

	private final Map<Long, Set<WebSocketSession>> viewers = new ConcurrentHashMap<>();
	private final BookingRepository bookings;
	private final ShowtimeRepository showtimes;
	private final ObjectMapper json;

	LiveSeats(BookingRepository bookings, ShowtimeRepository showtimes, ObjectMapper json) {
		this.bookings = bookings;
		this.showtimes = showtimes;
		this.json = json;
	}

	@Override
	public void afterConnectionEstablished(WebSocketSession session) throws IOException {
		Long showtimeId = showtimeId(session);
		if (showtimeId == null || !showtimes.existsById(showtimeId)) {
			session.close(CloseStatus.POLICY_VIOLATION);
			return;
		}
		// A phone that lost its connection doesn't say goodbye
		var limits = ((StandardWebSocketSession) session).getNativeSession(Session.class).getUserProperties();
		limits.put("org.apache.tomcat.websocket.READ_IDLE_TIMEOUT_MS", SILENCE_MS);
		// Nobody waits long for someone who doesn't read
		limits.put("org.apache.tomcat.websocket.BLOCKING_SEND_TIMEOUT", 2000L);
		var slowOnesAreDropped = new ConcurrentWebSocketSessionDecorator(session, 5000, 64 * 1024);
		var others = viewers.compute(showtimeId, (id, set) -> {
			var next = set == null ? ConcurrentHashMap.<WebSocketSession>newKeySet() : set;
			if (next.size() < MAX_VIEWERS) {
				next.add(slowOnesAreDropped);
			}
			return next;
		});
		if (!others.contains(slowOnesAreDropped)) {
			session.close(CloseStatus.SERVICE_OVERLOAD);
			return;
		}
		send(showtimeId);
	}

	@Override
	public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
		Long showtimeId = showtimeId(session);
		if (showtimeId == null) {
			return;
		}
		var left = viewers.computeIfPresent(showtimeId, (id, set) -> {
			set.removeIf(viewer -> viewer.getId().equals(session.getId()));
			return set.isEmpty() ? null : set;
		});
		if (left != null) {
			send(showtimeId);
		}
	}

	@Async
	@TransactionalEventListener
	void seatsChanged(SeatsChanged event) {
		send(event.showtimeId());
	}

	@Scheduled(fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
	void ping() {
		viewers.values().forEach(set -> set.forEach(session -> send(session, new PingMessage())));
	}

	/** One at a time, and the seats are read inside: the last message sent always has the latest seats. */
	private synchronized void send(Long showtimeId) {
		var sessions = viewers.get(showtimeId);
		if (sessions == null) {
			return;
		}
		var held = new ArrayList<Long>();
		var booked = new ArrayList<Long>();
		for (TakenSeat seat : bookings.findTakenSeats(showtimeId, Instant.now())) {
			(seat.status() == Booking.Status.HELD ? held : booked).add(seat.seatId());
		}
		var message = new TextMessage(json.writeValueAsString(new Snapshot(sessions.size(), held, booked)));
		sessions.forEach(session -> send(session, message));
	}

	private static void send(WebSocketSession session, WebSocketMessage<?> message) {
		try {
			session.sendMessage(message);
		}
		catch (IOException | RuntimeException e) {
			// Gone or too slow. afterConnectionClosed takes it off the list.
			try {
				session.close(CloseStatus.SESSION_NOT_RELIABLE);
			}
			catch (IOException ignored) {
				// already closed
			}
		}
	}

	/** From /api/showtimes/{id}/live, or null if it isn't a number. */
	private static Long showtimeId(WebSocketSession session) {
		String[] path = session.getUri().getPath().split("/");
		try {
			return Long.valueOf(path[path.length - 2]);
		}
		catch (NumberFormatException e) {
			return null;
		}
	}

	@Configuration
	@EnableWebSocket
	static class Config implements WebSocketConfigurer {

		private final LiveSeats liveSeats;
		private final String frontendUrl;

		Config(LiveSeats liveSeats, @Value("${app.frontend-url}") String frontendUrl) {
			this.liveSeats = liveSeats;
			this.frontendUrl = frontendUrl;
		}

		@Override
		public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
			registry.addHandler(liveSeats, "/api/showtimes/*/live").setAllowedOrigins(frontendUrl);
		}

	}

}
