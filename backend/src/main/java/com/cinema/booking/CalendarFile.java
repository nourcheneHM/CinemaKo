package com.cinema.booking;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.cinema.booking.BookingRepository.BookingRow;
import com.cinema.booking.BookingRepository.SeatRow;
import com.cinema.mail.Formats;

/** Paid bookings and approved hires as an iCalendar file (RFC 5545), which every calendar app can open. */
public final class CalendarFile {

	public static final String TYPE = "text/calendar;charset=UTF-8";

	private static final int MAX_OCTETS = 75;
	private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

	/** id stays the same for every download, so opening the file twice doesn't add it twice. */
	public record Entry(String id, Instant start, Instant end, String title, String hallName, String description) {
	}

	private CalendarFile() {
	}

	static String filename(BookingRow booking) {
		return "cinemako-" + booking.id() + ".ics";
	}

	static byte[] of(BookingRow booking, List<SeatRow> seats) {
		String seatNames = seats.stream().map(seat -> seat.rowLabel() + seat.number()).collect(Collectors.joining(", "));
		return of(new Entry("booking-" + booking.id(), booking.startsAt(), booking.startsAt().plus(Duration.ofMinutes(booking.durationMinutes())),
				booking.movieTitle(), booking.hallName(),
				Formats.of(booking.language()).text("calendar.booking", seatNames, booking.id())));
	}

	public static byte[] of(Entry entry) {
		return file(Stream.empty(), List.of(entry));
	}

	/** What a calendar app subscribes to. It shows the name, and asks again every hour if it follows the hint. */
	public static byte[] feed(List<Entry> entries) {
		return file(Stream.of("X-WR-CALNAME:CinemaKo", "X-PUBLISHED-TTL:PT1H"), entries);
	}

	private static byte[] file(Stream<String> header, List<Entry> entries) {
		var start = Stream.of("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//CinemaKo//Tickets//EN", "METHOD:PUBLISH");
		var events = entries.stream().flatMap(entry -> Stream.of("BEGIN:VEVENT",
				"UID:" + entry.id() + "@cinemako", "DTSTAMP:" + UTC.format(Instant.now()),
				"DTSTART:" + UTC.format(entry.start()), "DTEND:" + UTC.format(entry.end()),
				"SUMMARY:" + escape(entry.title()), "LOCATION:" + escape(entry.hallName() + ", CinemaKo"),
				"DESCRIPTION:" + escape(entry.description()), "END:VEVENT"));
		return Stream.of(start, header, events, Stream.of("END:VCALENDAR")).flatMap(lines -> lines)
			.map(line -> fold(line) + "\r\n")
			.collect(Collectors.joining())
			.getBytes(StandardCharsets.UTF_8);
	}

	private static String escape(String text) {
		return text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replaceAll("\\R", "\\\\n");
	}

	/** Continues long lines on the next one, after a space, without cutting a character in half. */
	private static String fold(String line) {
		var folded = new StringBuilder();
		int octets = 0;
		for (int character : line.codePoints().toArray()) {
			int size = Character.toString(character).getBytes(StandardCharsets.UTF_8).length;
			if (octets + size > MAX_OCTETS) {
				folded.append("\r\n ");
				octets = 1;
			}
			folded.appendCodePoint(character);
			octets += size;
		}
		return folded.toString();
	}

}
