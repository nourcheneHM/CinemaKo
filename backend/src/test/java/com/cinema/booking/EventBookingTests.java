package com.cinema.booking;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.cinema.mail.RecordingMailSender;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EventBookingTests extends BookingTestBase {

	@Autowired RecordingMailSender mail;

	@Test
	void anEventIsBookedPaidAndScannedLikeAFilm() throws Exception {
		long filmShowtime = showtime;
		String event = mvc.perform(post("/api/admin/events").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\":\"Quiz night\",\"description\":\"x\",\"hallId\":%d,\"startsAt\":\"%s\",\"durationMinutes\":60,\"basePrice\":20}"
				.formatted(hall, Instant.now().plus(3, ChronoUnit.DAYS))))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		try {
			showtime = JsonPath.<Integer>read(event, "$.showtimeId");
			aliceHoldsTwoSeats(); // STANDARD 20 + VIP 30
			checkout(alice).andExpect(status().isOk());
			webhook(COMPLETED).andExpect(status().isOk());

			mvc.perform(get("/api/me/bookings").with(user(alice))).andExpect(jsonPath("$[0].status").value("PAID"))
				.andExpect(jsonPath("$[0].movieTitle").value("Quiz night")).andExpect(jsonPath("$[0].total").value(50));
			var confirmed = mail.await("hold-alice@test.local", "Your booking is confirmed: Quiz night", "Booking: " + booking);
			assertThat(confirmed.text()).contains("Event: Quiz night", "A1, A2").doesNotContain("Film");
			assertThat(confirmed.attachments()).hasSize(2);
			byte[] ticket = mvc.perform(get("/api/bookings/" + booking + "/ticket").with(user(alice)))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
			verifyTicket(readQr(ticket)).andExpect(status().isOk());
		}
		finally {
			db.sql("DELETE FROM bookings WHERE showtime_id = ?").param(showtime).update();
			db.sql("DELETE FROM showtimes WHERE id = ?").param(showtime).update();
			db.sql("DELETE FROM movies WHERE id = ?").param(JsonPath.<Integer>read(event, "$.movieId")).update();
			db.sql("DELETE FROM events WHERE id = ?").param(JsonPath.<Integer>read(event, "$.id")).update();
			showtime = filmShowtime;
		}
	}

}
