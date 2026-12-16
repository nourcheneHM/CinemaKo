package com.cinema.booking;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import com.cinema.auth.User.Language;
import com.cinema.booking.BookingRepository.BookingRow;
import com.cinema.booking.BookingRepository.SeatRow;
import com.cinema.catalog.SeatType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CalendarTests extends BookingTestBase {

	@Test
	void fileHasTheTimesInUtcAndKeepsSpecialCharactersAndLongTitles() {
		String title = "Amélie; or, the \\ fabuleux destin 映画館で会いましょう 映画館で会いましょう 映画館で会いましょう";
		var booking = new BookingRow(7L, "a@test.local", 1L, 2L, title, "Grand Hall", Instant.parse("2026-12-31T22:30:00Z"),
				Booking.Status.PAID, null, null, null, 1L, null, 166, null, null, null, false, Language.en, null, BigDecimal.ZERO, BigDecimal.ZERO);
		var seats = List.of(new SeatRow(7L, "D", 6, SeatType.STANDARD, null), new SeatRow(7L, "D", 7, SeatType.STANDARD, null));

		String file = new String(CalendarFile.of(booking, seats), StandardCharsets.UTF_8);

		assertThat(file).startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n").endsWith("END:VEVENT\r\nEND:VCALENDAR\r\n");
		assertThat(file.split("\r\n")).allSatisfy(line -> {
			assertThat(line.getBytes(StandardCharsets.UTF_8)).hasSizeLessThanOrEqualTo(75);
			assertThat(line).doesNotContain("\n", "�");
		});
		assertThat(file.replace("\r\n ", "")).contains("\r\nDTSTART:20261231T223000Z\r\n", "\r\nDTEND:20270101T011600Z\r\n",
				"\r\nUID:booking-7@cinemako\r\n", "\r\nLOCATION:Grand Hall\\, CinemaKo\r\n",
				"\r\nSUMMARY:" + title.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,") + "\r\n",
				"\r\nDESCRIPTION:Seats: D6\\, D7\\nShow your QR code");
	}

	@Test
	void onlyTheOwnerGetsItAndOnlyOncePaid() throws Exception {
		aliceHoldsTwoSeats();
		String path = "/api/bookings/" + booking + "/calendar";
		mvc.perform(get(path).with(user(alice))).andExpect(status().isConflict());
		checkout(alice);
		webhook(COMPLETED);
		mvc.perform(get(path)).andExpect(status().isUnauthorized());
		mvc.perform(get(path).with(user(bob))).andExpect(status().isNotFound());
		mvc.perform(get(path).with(user(alice))).andExpect(status().isOk())
			.andExpect(content().contentType("text/calendar;charset=UTF-8"))
			.andExpect(content().string(org.hamcrest.Matchers.containsString("UID:booking-" + booking + "@")));
	}

}
