package com.cinema.booking;

import com.cinema.mail.RecordingMailSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class ReminderTests extends BookingTestBase {

	private static final String ALICE = "hold-alice@test.local";
	private static final String DAY_BEFORE = "See you on";
	private static final String SOON = "Starting soon";

	@Autowired RecordingMailSender mail;
	@Autowired ReminderService reminders;

	@BeforeEach
	void clear() {
		mail.clear();
	}

	@Test
	void eachReminderIsSentOnce() throws Exception {
		booking = paid("30 hours", "3 days");
		reminders.remind();
		mail.assertCount(0, ALICE, "", "Booking: " + booking);

		startsIn("23 hours 59 minutes");
		reminders.remind();
		reminders.remind();
		var dayBefore = mail.await(ALICE, DAY_BEFORE, "Booking: " + booking);
		assertThat(dayBefore.text()).contains("hold-test", "Seats: A1", "/me/tickets");
		assertThat(dayBefore.inline()).containsOnlyKeys("<qr>");
		assertThat(dayBefore.attachments()).isEmpty();

		startsIn("1 hour 59 minutes");
		reminders.remind();
		reminders.remind();
		mail.await(ALICE, SOON, "Booking: " + booking);
		mail.assertCount(2, ALICE, "", "Booking: " + booking);
	}

	/** starts and paid are counted from now: in how long, and how long ago. */
	@ParameterizedTest
	@CsvSource({ "3 hours, 1 minute, 0, 0", // paid a moment ago, the confirmation is enough
			"1 hour, 5 minutes, 0, 0", "1 hour, 3 hours, 0, 1", // paid on the day itself
			"5 hours, 3 days, 1, 0", "1 hour, 3 days, 0, 1", // the server was off when the first was due
			"-1 minutes, 3 days, 0, 0" })
	void onlyWhatIsStillUseful(String starts, String paid, int dayBefore, int soon) {
		booking = paid(starts, paid);
		reminders.remind();
		mail.assertCount(dayBefore, ALICE, DAY_BEFORE, "Booking: " + booking);
		mail.assertCount(soon, ALICE, SOON, "Booking: " + booking);
	}

	@ParameterizedTest
	@CsvSource({ "CANCELLED", "REFUNDED" })
	void notForBookingsThatEnded(String status) {
		booking = paid("1 hour", "3 days");
		db.sql("UPDATE bookings SET status = ? WHERE id = ?").params(status, booking).update();
		reminders.remind();
		mail.assertCount(0, ALICE, "", "Booking: " + booking);
	}

	private long paid(String starts, String paidAgo) {
		startsIn(starts);
		long id = insert("INSERT INTO bookings (user_id, showtime_id, status, total, paid_at) VALUES (%d, %d, 'PAID', 10, now() - interval '%s')"
			.formatted(alice, showtime, paidAgo));
		db.sql("INSERT INTO booking_seats (booking_id, showtime_id, seat_id, price) VALUES (?, ?, ?, 10)").params(id, showtime, seats.get(0)).update();
		return id;
	}

	private void startsIn(String interval) {
		db.sql("UPDATE showtimes SET starts_at = now() + CAST(? AS interval) WHERE id = ?").params(interval, showtime).update();
	}

}
