package com.cinema.auth;

import java.util.List;

import com.cinema.mail.Email;
import com.cinema.mail.Email.Link;
import com.cinema.mail.Mailer;
import jakarta.mail.MessagingException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class WelcomeEmail {

	record Registered(String email) {
	}

	private final Mailer mailer;
	private final String frontendUrl;

	WelcomeEmail(Mailer mailer, @Value("${app.frontend-url}") String frontendUrl) {
		this.mailer = mailer;
		this.frontendUrl = frontendUrl;
	}

	// Registering has no surrounding transaction: the user is already saved when the event arrives
	@Async
	@TransactionalEventListener(fallbackExecution = true)
	void send(Registered event) throws MessagingException {
		mailer.send(new Email(event.email(), "Welcome to CinemaKo", "Welcome to CinemaKo",
				List.of("Your account is ready. Pick a film, look at the screen from any seat in 3D, and book the one you like.",
						"Your tickets and invoices will arrive at this address."),
				List.of(), new Link("See what's on", frontendUrl)));
	}

}
