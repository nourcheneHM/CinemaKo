package com.cinema.mail;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.Locale;
import java.util.ResourceBundle;

import com.cinema.auth.User.Language;

/** Texts, prices and dates in one language, for emails, invoices and calendar files. */
public final class Formats {

	// The cinema's own time, wherever the server runs
	public static final ZoneId ZONE = ZoneId.of("Africa/Tunis");
	private static final ResourceBundle.Control NO_FALLBACK = ResourceBundle.Control
		.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

	private final Language language;
	private final Locale locale;
	private final ResourceBundle texts;

	private Formats(Language language) {
		this.language = language;
		// Tunisian French and Arabic, so that prices and months are written as here
		this.locale = language == Language.en ? Locale.UK : Locale.of(language.name(), "TN");
		this.texts = ResourceBundle.getBundle("texts.texts", Locale.of(language.name()), NO_FALLBACK);
	}

	public static Formats of(Language language) {
		return new Formats(language);
	}

	/** For answers to a request: the website sends its language in Accept-Language. */
	public static Formats of(Locale requested) {
		for (var language : Language.values()) {
			if (language.name().equals(requested.getLanguage())) {
				return of(language);
			}
		}
		return of(Language.fr);
	}

	public String language() {
		return language.name();
	}

	public boolean isRtl() {
		return language == Language.ar;
	}

	public String text(String key, Object... values) {
		return texts.getString(key).formatted(values);
	}

	/** The snacks we started with have translations. Names added by an admin stay as they were typed. */
	public String snack(String name) {
		return texts.containsKey("snack." + name) ? texts.getString("snack." + name) : name;
	}

	public String price(BigDecimal amount) {
		var format = (DecimalFormat) NumberFormat.getCurrencyInstance(locale);
		format.setCurrency(Currency.getInstance("TND"));
		if (language == Language.en) {
			format.applyPattern("¤\u00a0#,##0.000"); // British prices have two decimals, dinars have three
		}
		// The invoice's font has no narrow space and no direction mark
		return format.format(amount).replace(' ', ' ').replace("‏", "");
	}

	public String date(Instant instant) {
		return format("format.date", instant);
	}

	public String dayAndTime(Instant instant) {
		return format("format.dayAndTime", instant);
	}

	public String time(Instant instant) {
		return DateTimeFormatter.ofPattern("HH:mm").withZone(ZONE).format(instant);
	}

	private String format(String pattern, Instant instant) {
		return DateTimeFormatter.ofPattern(texts.getString(pattern), locale).withZone(ZONE).format(instant);
	}

}
