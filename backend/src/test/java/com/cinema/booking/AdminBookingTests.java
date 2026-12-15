package com.cinema.booking;

import java.util.List;
import java.util.Map;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminBookingTests extends BookingTestBase {

	@Test
	void dashboardCountsOnlyWhatWasPaidToday() throws Exception {
		// Noon in Tunis is today there, whatever time the test runs
		db.sql("UPDATE showtimes SET starts_at = (date_trunc('day', now() AT TIME ZONE 'Africa/Tunis') + interval '12 hours') AT TIME ZONE 'Africa/Tunis' WHERE id = ?")
			.param(showtime).update();
		var before = admin("/api/admin/dashboard");

		long paid = insertBooking("PAID", "now()", "25.03", 0, 1);
		insertBooking("PAID", "now() - interval '2 days'", "10.01", 4);
		insertBooking("HELD", "NULL", "10.01", 5);

		var after = admin("/api/admin/dashboard");
		assertThat(number(after, "$.sales") - number(before, "$.sales")).isEqualTo(25.03, org.assertj.core.data.Offset.offset(0.001));
		assertThat(number(after, "$.bookings") - number(before, "$.bookings")).isEqualTo(1);
		List<Map<String, Object>> showing = after.read("$.showings[?(@.showtimeId == " + showtime + ")]");
		// Paid seats only, whenever they were paid
		assertThat(showing).singleElement().satisfies(row -> assertThat(row).containsEntry("soldSeats", 3).containsEntry("capacity", 12));

		List<Map<String, Object>> row = admin("/api/admin/bookings").read("$[?(@.id == " + paid + ")]");
		assertThat(row).singleElement().satisfies(found -> assertThat(found).containsEntry("email", "hold-alice@test.local")
			.containsEntry("seats", "A1, A2").containsEntry("status", "PAID"));
	}

	@Test
	void customersCannotSeeThem() throws Exception {
		for (String path : List.of("/api/admin/dashboard", "/api/admin/bookings")) {
			mvc.perform(get(path)).andExpect(status().isUnauthorized());
			mvc.perform(get(path).with(user(alice))).andExpect(status().isForbidden());
		}
	}

	private long insertBooking(String status, String paidAt, String total, int... seatIndexes) {
		long id = insert("INSERT INTO bookings (user_id, showtime_id, status, hold_expires_at, total, paid_at) VALUES (%d, %d, '%s', now() + interval '5 minutes', %s, %s)"
			.formatted(alice, showtime, status, total, paidAt));
		for (int index : seatIndexes) {
			db.sql("INSERT INTO booking_seats (booking_id, showtime_id, seat_id, price) VALUES (?, ?, ?, 10)")
				.params(id, showtime, seats.get(index)).update();
		}
		return id;
	}

	private DocumentContext admin(String path) throws Exception {
		return JsonPath.parse(mvc.perform(get(path).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
	}

	private static double number(DocumentContext json, String path) {
		return json.<Number>read(path).doubleValue();
	}

}
