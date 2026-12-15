package com.cinema.mail;

import java.util.List;

/**
 * Content of one email. Every email uses the same HTML template, and the plain-text version is built from the same
 * fields, so the two can't drift apart.
 */
public record Email(String to, String subject, String heading, List<String> paragraphs, List<Detail> details,
		Link link, byte[] qrPng, Attachment attachment) {

	public record Detail(String label, String value) {
	}

	public record Link(String label, String url) {
	}

	public record Attachment(String filename, byte[] pdf) {
	}

	public Email(String to, String subject, String heading, List<String> paragraphs, List<Detail> details, Link link) {
		this(to, subject, heading, paragraphs, details, link, null, null);
	}

	String text() {
		var text = new StringBuilder(heading).append("\n\n");
		paragraphs.forEach(paragraph -> text.append(paragraph).append("\n\n"));
		details.forEach(detail -> text.append(detail.label()).append(": ").append(detail.value()).append('\n'));
		if (link != null) {
			text.append('\n').append(link.label()).append(": ").append(link.url()).append('\n');
		}
		return text.append("\nCinemaKo\n").toString();
	}

}
