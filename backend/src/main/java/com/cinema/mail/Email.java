package com.cinema.mail;

import java.util.List;

/**
 * Content of one email. Every email uses the same HTML template, and the plain-text version is built from the same
 * fields, so the two can't drift apart.
 */
public record Email(String to, Formats formats, String subject, String heading, List<String> paragraphs, List<Detail> details,
		Link link, byte[] qrPng, List<Attachment> attachments) {

	public record Detail(String label, String value) {
	}

	public record Link(String label, String url) {
	}

	public record Attachment(String filename, String type, byte[] content) {
	}

	public Email(String to, Formats formats, String subject, String heading, List<String> paragraphs, List<Detail> details,
			Link link) {
		this(to, formats, subject, heading, paragraphs, details, link, null, List.of());
	}

	String text() {
		var text = new StringBuilder(heading).append("\n\n");
		paragraphs.forEach(paragraph -> text.append(paragraph).append("\n\n"));
		details.forEach(detail -> text.append(labelled(detail.label(), detail.value())).append('\n'));
		if (link != null) {
			text.append('\n').append(labelled(link.label(), link.url())).append('\n');
		}
		return text.append("\nCinemaKo\n").toString();
	}

	private String labelled(String label, String value) {
		return formats.text("format.label", label, value);
	}

}
