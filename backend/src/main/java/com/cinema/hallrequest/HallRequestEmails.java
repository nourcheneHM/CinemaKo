package com.cinema.hallrequest;

import java.util.ArrayList;
import java.util.List;

import com.cinema.mail.Email;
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
class HallRequestEmails {

	enum Step { RECEIVED, APPROVED, REJECTED, CANCELLED_BY_CUSTOMER, CANCELLED_BY_CINEMA }

	record HallRequestEvent(Long requestId, Step step) {
	}

	private final HallRequestRepository requests;
	private final Mailer mailer;
	private final String frontendUrl;

	HallRequestEmails(HallRequestRepository requests, Mailer mailer, @Value("${app.frontend-url}") String frontendUrl) {
		this.requests = requests;
		this.mailer = mailer;
		this.frontendUrl = frontendUrl;
	}

	@Async
	@TransactionalEventListener
	void send(HallRequestEvent event) throws MessagingException {
		var request = requests.findDto(event.requestId());
		if (request == null) {
			return; // deleted in the meantime
		}
		String heading = switch (event.step()) {
			case RECEIVED -> "We received your hall request";
			case APPROVED -> "Your hall request is approved";
			case REJECTED -> "We can't host your event this time";
			case CANCELLED_BY_CUSTOMER -> "Your hall request is cancelled";
			case CANCELLED_BY_CINEMA -> "We had to cancel your private hire";
		};
		String paragraph = switch (event.step()) {
			case RECEIVED -> "We'll check whether the hall is free and email you our answer.";
			case APPROVED -> "The hall is reserved for you at the time below.";
			case REJECTED -> "We had to turn down your request for the time below. You can send a new one for another time or hall.";
			case CANCELLED_BY_CUSTOMER -> "You cancelled it, so the hall is no longer reserved for you. You can send a new request at any time.";
			case CANCELLED_BY_CINEMA -> "We're sorry: the hall is no longer reserved for you at the time below. You can send a new request for another time or hall.";
		};
		var details = new ArrayList<>(List.of(new Detail("Hall", request.hallName()),
				new Detail("From", Formats.dayAndTime(request.startsAt())),
				new Detail("Until", Formats.dayAndTime(request.endsAt())),
				new Detail("Guests", String.valueOf(request.guestCount())),
				new Detail("Request", request.id().toString())));
		// Their own cancellation isn't an answer from us, so an older note doesn't belong in it
		if (request.adminNote() != null && event.step() != Step.CANCELLED_BY_CUSTOMER) {
			details.add(new Detail("Note from us", request.adminNote()));
		}
		var link = switch (event.step()) {
			case RECEIVED, APPROVED -> new Link("See your requests", frontendUrl + "/account/requests");
			default -> new Link("Send a new request", frontendUrl + "/private-hire");
		};
		mailer.send(new Email(request.email(), heading + ": " + request.hallName(), heading, List.of(paragraph), details, link));
	}

}
