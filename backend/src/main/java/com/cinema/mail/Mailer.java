package com.cinema.mail;

import java.util.concurrent.TimeUnit;

import jakarta.mail.MessagingException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Component
public class Mailer {

	/** Ends the address of a deleted account. Nothing is sent to it. */
	public static final String NO_MAILBOX = "@deleted.invalid";

	private final JavaMailSender sender;
	private final TemplateEngine templates;
	private final String from;

	Mailer(JavaMailSender sender, TemplateEngine templates, @Value("${app.mail-from}") String from) {
		this.sender = sender;
		this.templates = templates;
		this.from = from;
	}

	/** Blocks while sending, so call it only from an @Async listener. */
	// shortcut: waiting emails live in memory and are lost if the app stops; store them in a table if that matters
	@Retryable(includes = MailException.class, maxRetries = 3, delay = 2, multiplier = 5, timeUnit = TimeUnit.SECONDS)
	public void send(Email email) throws MessagingException {
		if (email.to().endsWith(NO_MAILBOX)) {
			return;
		}
		var context = new Context();
		context.setVariable("email", email);

		var message = sender.createMimeMessage();
		var helper = new MimeMessageHelper(message, true, "UTF-8");
		helper.setFrom(from);
		helper.setTo(email.to());
		helper.setSubject(email.subject());
		helper.setText(email.text(), templates.process("mail/email", context));
		if (email.qrPng() != null) {
			helper.addInline("qr", new ByteArrayResource(email.qrPng()), "image/png");
		}
		if (email.attachment() != null) {
			helper.addAttachment(email.attachment().filename(), new ByteArrayResource(email.attachment().pdf()),
					"application/pdf");
		}
		sender.send(message);
	}

}
