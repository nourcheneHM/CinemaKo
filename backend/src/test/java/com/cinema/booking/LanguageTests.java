package com.cinema.booking;

import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.Locale;
import java.util.ResourceBundle;

import com.cinema.mail.RecordingMailSender;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** What customers receive is in the language of their account. */
class LanguageTests extends BookingTestBase {

	private static final String ALICE = "hold-alice@test.local";

	@Autowired RecordingMailSender mail;
	@Autowired TicketTokens tokens;

	@Test
	void everyTextExistsInEveryLanguageWithTheSameBlanks() {
		var english = ResourceBundle.getBundle("texts.texts_en", Locale.ROOT);
		for (String language : new String[] { "fr", "ar" }) {
			var other = ResourceBundle.getBundle("texts.texts_" + language, Locale.ROOT);
			assertThat(other.keySet()).containsAll(english.keySet());
			assertThat(other.keySet().stream().filter(key -> !key.startsWith("snack."))).hasSameSizeAs(english.keySet());
			for (Enumeration<String> keys = english.getKeys(); keys.hasMoreElements();) {
				String key = keys.nextElement();
				assertThat(other.getString(key).split("%s", -1)).as(key).hasSameSizeAs(english.getString(key).split("%s", -1));
			}
		}
	}

	@Test
	void frenchCustomersGetFrenchEmailsInvoicesAndCalendarFiles() throws Exception {
		var confirmed = payAs("fr", "Votre réservation est confirmée");
		assertThat(confirmed.html()).contains("lang=\"fr\"", "dir=\"ltr\"", "Quand", " à ");
		assertThat(confirmed.text()).contains("Total : 25,030\u00a0DT");
		assertThat(attachment(confirmed, ".ics")).contains("Places : A1\\, A2");
		assertThat(pdfText(confirmed)).contains("Facture CK-", "Client : " + ALICE, "Place A1", "Total payé", "25,030 DT");
	}

	@Test
	void arabicCustomersGetEverythingFromRightToLeft() throws Exception {
		var confirmed = payAs("ar", "تم تأكيد حجزك");
		assertThat(confirmed.html()).contains("lang=\"ar\"", "dir=\"rtl\"", "المقاعد", "على الساعة", "د.ت");
		assertThat(attachment(confirmed, ".ics").replace("\r\n ", "")).contains("المقاعد: A1\\, A2");
		// In a PDF, Arabic letters are stored in the shape they have in the word. A box instead of a letter would be missing here
		assertThat(pdfText(confirmed)).contains("CK-", ALICE, "A1").matches("(?s).*[\\ufe70-\\ufefc]{4}.*");
	}

	@Test
	void theScannerAnswersInTheLanguageOfTheWebsite() throws Exception {
		payAs("ar", "تم تأكيد حجزك");
		String token = tokens.create(booking);
		verifyTicket(token);
		mvc.perform(post("/api/admin/tickets/verify").header("Accept-Language", "fr")
			.with(SecurityMockMvcRequestPostProcessors.jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
			.contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + token + "\"}"))
			.andExpect(jsonPath("$.detail").value(startsWith("Ce billet a déjà été utilisé le ")));
	}

	private RecordingMailSender.Received payAs(String language, String subject) throws Exception {
		db.sql("UPDATE users SET language = ? WHERE id = ?").params(language, alice).update();
		aliceHoldsTwoSeats();
		checkout(alice);
		webhook(COMPLETED);
		return mail.await(ALICE, subject, String.valueOf(booking));
	}

	private static String attachment(RecordingMailSender.Received sent, String ending) {
		return new String(bytes(sent, ending), StandardCharsets.UTF_8);
	}

	private static String pdfText(RecordingMailSender.Received sent) throws Exception {
		try (var reader = new PdfReader(bytes(sent, ".pdf"))) {
			return new PdfTextExtractor(reader).getTextFromPage(1).replaceAll("[\\s\\u00a0]+", " ");
		}
	}

	private static byte[] bytes(RecordingMailSender.Received sent, String ending) {
		String name = sent.attachments().keySet().stream().filter(key -> key.endsWith(ending)).findFirst().orElseThrow();
		return sent.attachments().get(name);
	}

}
