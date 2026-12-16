package com.cinema.mail;

import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.mail.BodyPart;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import org.awaitility.Awaitility;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;

/** Keeps the emails instead of sending them. */
@TestComponent
@Primary
public class RecordingMailSender extends JavaMailSenderImpl {

	public static final Duration DELAY = Duration.ofSeconds(3);

	/** inline is keyed by content id, attachments by filename. */
	public record Received(String to, String subject, String text, String html, Map<String, byte[]> inline,
			Map<String, byte[]> attachments) {
	}

	private final List<Received> received = new CopyOnWriteArrayList<>();
	private final AtomicBoolean failNext = new AtomicBoolean();
	private final AtomicInteger failures = new AtomicInteger();

	@Override
	public void send(MimeMessage message) {
		if (failNext.compareAndSet(true, false)) {
			try {
				Thread.sleep(DELAY);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			failures.incrementAndGet();
			throw new MailSendException("mail server is down");
		}
		try {
			message.saveChanges();
			var parts = new Parts();
			parts.read(message);
			received.add(new Received(message.getAllRecipients()[0].toString(), message.getSubject(), parts.text,
					parts.html, parts.inline, parts.attachments));
		}
		catch (MessagingException | IOException e) {
			throw new IllegalStateException(e);
		}
	}

	public void clear() {
		received.clear();
	}

	/** Who got an email with this subject, in the order it was sent. */
	public List<String> recipients(String subject) {
		return received.stream().filter(email -> email.subject().startsWith(subject)).map(Received::to).toList();
	}

	/** Waits for an email with this recipient, subject and piece of plain text. */
	public Received await(String to, String subject, String text) {
		return Awaitility.await().atMost(Duration.ofSeconds(15))
			.until(() -> find(to, subject, text), found -> !found.isEmpty()).getFirst();
	}

	/** Also waits a moment, so that an unwanted extra email has time to show up. */
	public void assertCount(int count, String to, String subject, String text) {
		Awaitility.await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(5))
			.untilAsserted(() -> assertThat(find(to, subject, text)).hasSize(count));
	}

	public void delayAndFailNext() {
		failures.set(0);
		failNext.set(true);
	}

	public int failures() {
		return failures.get();
	}

	private List<Received> find(String to, String subject, String text) {
		return received.stream()
			.filter(email -> email.to().equals(to) && email.subject().startsWith(subject) && email.text().contains(text))
			.toList();
	}

	private static class Parts {

		String text;
		String html;
		final Map<String, byte[]> inline = new HashMap<>();
		final Map<String, byte[]> attachments = new HashMap<>();

		void read(Part part) throws MessagingException, IOException {
			if (part.getContent() instanceof Multipart multipart) {
				for (int i = 0; i < multipart.getCount(); i++) {
					read(multipart.getBodyPart(i));
				}
			}
			else if (part.isMimeType("text/plain")) {
				text = ((String) part.getContent()).replace("\r\n", "\n");
			}
			else if (part.isMimeType("text/html")) {
				html = (String) part.getContent();
			}
			else if (Part.ATTACHMENT.equals(part.getDisposition())) {
				attachments.put(part.getFileName(), part.getInputStream().readAllBytes());
			}
			else {
				inline.put(((BodyPart) part).getHeader("Content-ID")[0], part.getInputStream().readAllBytes());
			}
		}

	}

}
