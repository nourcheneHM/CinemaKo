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
		var formats = Formats.of(request.language());
		String heading = formats.text("hire." + event.step() + ".heading");
		var details = new ArrayList<>(List.of(new Detail(formats.text("label.hall"), request.hallName()),
				new Detail(formats.text("label.from"), formats.dayAndTime(request.startsAt())),
				new Detail(formats.text("label.until"), formats.dayAndTime(request.endsAt())),
				new Detail(formats.text("label.guests"), String.valueOf(request.guestCount())),
				new Detail(formats.text("label.request"), request.id().toString())));
		// Their own cancellation isn't an answer from us, so an older note doesn't belong in it
		if (request.adminNote() != null && event.step() != Step.CANCELLED_BY_CUSTOMER) {
			details.add(new Detail(formats.text("label.note"), request.adminNote()));
		}
		var link = switch (event.step()) {
			case RECEIVED, APPROVED -> new Link(formats.text("hire.link"), frontendUrl + "/me/hire");
			default -> new Link(formats.text("hire.newLink"), frontendUrl + "/private-hire");
		};
		mailer.send(new Email(request.email(), formats, formats.text("format.label", heading, request.hallName()), heading,
				List.of(formats.text("hire." + event.step() + ".text")), details, link));
	}

}
