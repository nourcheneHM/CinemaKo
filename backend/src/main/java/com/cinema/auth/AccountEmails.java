package com.cinema.auth;

import java.util.List;

import com.cinema.mail.Email;
import com.cinema.mail.Email.Link;
import com.cinema.mail.Formats;
import com.cinema.mail.Mailer;
import jakarta.mail.MessagingException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Emails about the account. Each method queues one; it is sent after the transaction has committed. */
@Component
class AccountEmails {

	record Queued(Email email) {
	}

	private final ApplicationEventPublisher events;
	private final Mailer mailer;
	private final String frontendUrl;

	AccountEmails(ApplicationEventPublisher events, Mailer mailer, @Value("${app.frontend-url}") String frontendUrl) {
		this.events = events;
		this.mailer = mailer;
		this.frontendUrl = frontendUrl;
	}

	// The token comes after a #, which browsers never send to a server, so it can't end up in a log
	void welcome(User user, String token) {
		queue(user, user.getEmail(), "welcome", "/verify-email#" + token, "");
	}

	void resetLink(User user, String token) {
		queue(user, user.getEmail(), "reset", "/reset-password#" + token, "");
	}

	void confirmNewEmail(User user, String newEmail, String token) {
		queue(user, newEmail, "confirm", "/confirm-email#" + token, "");
	}

	void emailChangeNotice(User user, String newEmail) {
		queue(user, user.getEmail(), "emailChange", "/me/settings#security", newEmail);
	}

	void passwordChanged(User user) {
		queue(user, user.getEmail(), "passwordChanged", "/forgot-password", "");
	}

	private void queue(User user, String to, String texts, String path, String value) {
		var formats = Formats.of(user.getLanguage());
		String heading = formats.text(texts + ".heading");
		events.publishEvent(new Queued(new Email(to, formats, heading, heading,
				List.of(formats.text(texts + ".text", value), formats.text(texts + ".text2")), List.of(),
				new Link(formats.text(texts + ".link"), frontendUrl + path))));
	}

	// Registering has no surrounding transaction: the user is already saved when the event arrives
	@Async
	@TransactionalEventListener(fallbackExecution = true)
	void send(Queued event) throws MessagingException {
		mailer.send(event.email());
	}

}
