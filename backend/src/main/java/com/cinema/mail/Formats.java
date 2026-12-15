package com.cinema.mail;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.Locale;

/** Prices and dates in emails and invoices, written as on the website. */
public final class Formats {

	// The cinema's own time, wherever the server runs
	private static final ZoneId ZONE = ZoneId.of("Africa/Tunis");
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH).withZone(ZONE);
	private static final DateTimeFormatter DAY_AND_TIME = DateTimeFormatter
		.ofPattern("EEEE d MMMM 'at' HH:mm", Locale.ENGLISH).withZone(ZONE);
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZONE);

	private Formats() {
	}

	public static String price(BigDecimal amount) {
		var format = NumberFormat.getCurrencyInstance(Locale.of("fr", "TN"));
		format.setCurrency(Currency.getInstance("TND"));
		// PDF's built-in fonts have no narrow space
		return format.format(amount).replace('\u202f', '\u00a0');
	}

	public static String date(Instant instant) {
		return DATE.format(instant);
	}

	public static String dayAndTime(Instant instant) {
		return DAY_AND_TIME.format(instant);
	}

	public static String time(Instant instant) {
		return TIME.format(instant);
	}

}
