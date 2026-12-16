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
		mailer.send(switch (event.type()) {
			case HELD -> email(booking, seats, snacks, "Your seats are held until " + Formats.time(booking.holdExpiresAt()),
					"Pay before " + Formats.time(booking.holdExpiresAt()) + " to keep your seats. After that, other people can book them.",
					payLink("Pay for your seats", booking));
			case EXPIRED -> email(booking, seats, snacks, "Your hold has expired",
					"We didn't receive a payment in time, so your seats are free again. If a payment still comes through, we refund it automatically.",
					new Link("Choose seats again", frontendUrl + "/movies/" + booking.movieId()));
			case PAYMENT_FAILED -> email(booking, seats, snacks, "Your payment didn't go through",
					"Your card wasn't charged. Your seats are still held until " + Formats.time(booking.holdExpiresAt())
							+ ", so you can try again or use another card.",
					payLink("Try again", booking));
			case REFUNDED -> email(booking, seats, snacks, "Your payment was refunded",
					"Your payment arrived after the hold had ended, and the seats were no longer yours. We have refunded the full amount to your card. Banks usually need 5 to 10 days to show it.",
					new Link("Choose seats again", frontendUrl + "/movies/" + booking.movieId()));
			case TICKET_USED -> email(booking, seats, snacks, "Your ticket was scanned",
					"Your ticket was scanned on " + Formats.dayAndTime(booking.ticketUsedAt())
							+ " and can't be used again. Enjoy!",
					null);
			case PAID -> {
				var confirmed = email(booking, seats, snacks, "Your booking is confirmed",
						"Show this QR code at the entrance. It covers all your seats. Your invoice is attached, and a calendar file that adds it to your calendar.",
						new Link("See your bookings", frontendUrl + "/me/tickets"));
				yield new Email(confirmed.to(), confirmed.subject(), confirmed.heading(), confirmed.paragraphs(),
						confirmed.details(), confirmed.link(), tokens.qrPng(booking.id()),
						List.of(new Attachment(Invoice.number(booking) + ".pdf", "application/pdf", Invoice.pdf(booking, seats, snacks)),
								new Attachment(CalendarFile.filename(booking), CalendarFile.TYPE, CalendarFile.of(booking, seats))));
			}
		});
	}

	private Link payLink(String label, BookingRow booking) {
		return new Link(label, frontendUrl + "/checkout/" + booking.id());
	}

	private static Email email(BookingRow booking, List<SeatRow> seats, List<SnackRow> snacks, String heading,
			String paragraph, Link link) {
		var details = new ArrayList<Detail>();
		details.add(new Detail(booking.isEvent() ? "Event" : "Film", booking.movieTitle()));
		details.add(new Detail("When", Formats.dayAndTime(booking.startsAt())));
		details.add(new Detail("Hall", booking.hallName()));
		// Empty once the seats were freed
		if (!seats.isEmpty()) {
			details.add(new Detail("Seats", seats.stream().map(seat -> seat.rowLabel() + seat.number())
				.collect(Collectors.joining(", "))));
		}
		if (!snacks.isEmpty()) {
			details.add(new Detail("Snacks", snacks.stream().map(snack -> snack.quantity() + " x " + snack.name())
				.collect(Collectors.joining(", "))));
		}
		if (booking.pickupCode() != null) {
			details.add(new Detail("Snack pickup code", booking.pickupCode()));
		}
		details.add(new Detail("Total", Formats.price(booking.total())));
		details.add(new Detail("Booking", booking.id().toString()));
		return new Email(booking.email(), heading + ": " + booking.movieTitle(), heading, List.of(paragraph), details, link);
	}

}
