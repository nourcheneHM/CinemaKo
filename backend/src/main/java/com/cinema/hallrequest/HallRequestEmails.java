package com.cinema.hallrequest;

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

	/** A request was received (PENDING), approved or rejected. */
	record HallRequestEvent(Long requestId, HallRequest.Status status) {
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
		String heading = switch (event.status()) {
			case PENDING -> "We received your hall request";
			case APPROVED -> "Your hall request is approved";
			case REJECTED -> "We can't host your event this time";
		};
		String paragraph = switch (event.status()) {
			case PENDING -> "We'll check whether the hall is free and email you our answer.";
			case APPROVED -> "The hall is reserved for you at the time below.";
			case REJECTED -> "We had to turn down your request for the time below. You can send a new one for another time or hall.";
		};
		mailer.send(new Email(request.email(), heading + ": " + request.hallName(), heading, List.of(paragraph),
				List.of(new Detail("Hall", request.hallName()),
						new Detail("From", Formats.dayAndTime(request.startsAt())),
						new Detail("Until", Formats.dayAndTime(request.endsAt())),
						new Detail("Guests", String.valueOf(request.guestCount())),
						new Detail("Request", request.id().toString())),
				event.status() == HallRequest.Status.REJECTED
						? new Link("Send a new request", frontendUrl + "/private-hire") : null));
	}

}
