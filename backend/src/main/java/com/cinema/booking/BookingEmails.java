package com.cinema.booking;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import com.cinema.booking.BookingRepository.BookingRow;
import com.cinema.booking.BookingRepository.SeatRow;
import com.cinema.booking.BookingRepository.SnackRow;
import com.cinema.mail.Email;
import com.cinema.mail.Email.Attachment;
import com.cinema.mail.Email.Detail;
import com.cinema.mail.Email.Link;
import com.cinema.mail.Formats;
import com.cinema.mail.Mailer;
import jakarta.mail.MessagingException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class BookingEmails {

	private final BookingRepository bookings;
	private final TicketTokens tokens;
	private final Mailer mailer;
	private final String frontendUrl;

	BookingEmails(BookingRepository bookings, TicketTokens tokens, Mailer mailer,
			@Value("${app.frontend-url}") String frontendUrl) {
		this.bookings = bookings;
		this.tokens = tokens;
		this.mailer = mailer;
		this.frontendUrl = frontendUrl;
	}

	@Async
	@TransactionalEventListener
	void send(BookingEvent event) throws MessagingException {
		var booking = bookings.findRow(event.bookingId());
		if (booking == null) {
			return; // deleted in the meantime
		}
		var seats = bookings.findSeats(event.bookingId());
		var snacks = bookings.findSnacks(event.bookingId());
		var formats = Formats.of(booking.language());
		mailer.send(switch (event.type()) {
			case HELD -> email(formats, booking, seats, snacks, "held", formats.time(booking.holdExpiresAt()), "/checkout/" + booking.id());
			case EXPIRED -> email(formats, booking, seats, snacks, "expired", "", "/movies/" + booking.movieId());
			case PAYMENT_FAILED -> email(formats, booking, seats, snacks, "failed", formats.time(booking.holdExpiresAt()), "/checkout/" + booking.id());
			case REFUNDED -> email(formats, booking, seats, snacks, "refunded", "", "/movies/" + booking.movieId());
			case TICKET_USED -> email(formats, booking, seats, snacks, "used", formats.dayAndTime(booking.ticketUsedAt()), null);
			case REMINDER_24H -> withTicket(email(formats, booking, seats, snacks, "reminder24", formats.dayAndTime(booking.startsAt()), "/me/tickets"),
					booking, List.of());
			case REMINDER_2H -> withTicket(email(formats, booking, seats, snacks, "reminder2", formats.time(booking.startsAt()), "/me/tickets"),
					booking, List.of());
			case PAID -> withTicket(email(formats, booking, seats, snacks, "paid", "", "/me/tickets"), booking,
					List.of(new Attachment(Invoice.number(booking) + ".pdf", "application/pdf", Invoice.pdf(booking, seats, snacks)),
							new Attachment(CalendarFile.filename(booking), CalendarFile.TYPE, CalendarFile.of(booking, seats))));
		});
	}

	private Email withTicket(Email email, BookingRow booking, List<Attachment> attachments) {
		return new Email(email.to(), email.formats(), email.subject(), email.heading(), email.paragraphs(), email.details(), email.link(),
				tokens.qrPng(booking.id()), attachments);
	}

	/** texts is the first part of the keys, value what the heading and the text say. No path, no button. */
	private Email email(Formats formats, BookingRow booking, List<SeatRow> seats, List<SnackRow> snacks, String texts,
			String value, String path) {
		var details = new ArrayList<Detail>();
		details.add(new Detail(formats.text(booking.isEvent() ? "label.event" : "label.film"), booking.movieTitle()));
		details.add(new Detail(formats.text("label.when"), formats.dayAndTime(booking.startsAt())));
		details.add(new Detail(formats.text("label.hall"), booking.hallName()));
		// Empty once the seats were freed
		if (!seats.isEmpty()) {
			details.add(new Detail(formats.text("label.seats"), seats.stream().map(seat -> seat.rowLabel() + seat.number())
				.collect(Collectors.joining(", "))));
		}
		if (!snacks.isEmpty()) {
			details.add(new Detail(formats.text("label.snacks"), snacks.stream().map(snack -> formats.snack(snack.name()) + " × " + snack.quantity())
				.collect(Collectors.joining(", "))));
		}
		if (booking.pickupCode() != null) {
			details.add(new Detail(formats.text("label.pickupCode"), booking.pickupCode()));
		}
		details.add(new Detail(formats.text("label.total"), formats.price(booking.total())));
		details.add(new Detail(formats.text("label.booking"), booking.id().toString()));
		String heading = formats.text(texts + ".heading", value);
		return new Email(booking.email(), formats, formats.text("format.label", heading, booking.movieTitle()), heading,
				List.of(formats.text(texts + ".text", value)), details,
				path == null ? null : new Link(formats.text(texts + ".link"), frontendUrl + path));
	}

}
