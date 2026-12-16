package com.cinema.auth;

import java.util.List;

import com.cinema.mail.Email;
import com.cinema.mail.Email.Link;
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

	void welcome(String to) {
		queue(to, "Welcome to CinemaKo", new Link("See what's on", frontendUrl),
				"Your account is ready. Pick a film, look at the screen from any seat in 3D, and book the one you like.",
				"Your tickets and invoices will arrive at this address.");
	}

	// The token comes after a #, which browsers never send to a server, so it can't end up in a log
	void resetLink(String to, String token) {
		queue(to, "Choose a new password", new Link("Choose a new password", frontendUrl + "/reset-password#" + token),
				"Someone asked to reset the password of your CinemaKo account. The link works once, for 30 minutes.",
				"If it wasn't you, ignore this email. Your password stays the same.");
	}

	void confirmNewEmail(String to, String token) {
		queue(to, "Confirm your new email address", new Link("Confirm this address", frontendUrl + "/confirm-email#" + token),
				"Confirm that you want to use this address for your CinemaKo account. The link works once, for 30 minutes.",
				"If you didn't ask for this, ignore this email.");
	}

	void emailChangeNotice(String to, String newEmail) {
		queue(to, "Your email address is about to change", new Link("Change your password", frontendUrl + "/me/settings#security"),
				"Someone asked to change the email address of your CinemaKo account to " + newEmail
						+ ". This address stops working for your account once the new one is confirmed.",
				"If it wasn't you, change your password now. That also cancels the request.");
	}

	void passwordChanged(String to) {
		queue(to, "Your password was changed", new Link("Reset your password", frontendUrl + "/forgot-password"),
				"The password of your CinemaKo account was just changed, and every device was logged out.",
				"If it wasn't you, reset your password now.");
	}

	private void queue(String to, String subject, Link link, String... paragraphs) {
		events.publishEvent(new Queued(new Email(to, subject, subject, List.of(paragraphs), List.of(), link)));
	}

	// Registering has no surrounding transaction: the user is already saved when the event arrives
	@Async
	@TransactionalEventListener(fallbackExecution = true)
	void send(Queued event) throws MessagingException {
		mailer.send(event.email());
	}

}
