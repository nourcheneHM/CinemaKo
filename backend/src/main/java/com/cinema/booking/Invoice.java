package com.cinema.booking;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.ZoneOffset;
import java.util.List;

import com.cinema.booking.BookingRepository.BookingRow;
import com.cinema.booking.BookingRepository.SeatRow;
import com.cinema.booking.BookingRepository.SnackRow;
import com.cinema.mail.Formats;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

/** The PDF attached to the confirmation email, in the customer's language. */
// shortcut: the embedded font has Latin and Arabic letters only; add another one before showing films with, say, Japanese titles
final class Invoice {

	private static final Color INK = new Color(0x1c0f0f);
	private static final Color LINE = new Color(0xe0d2c4);
	private static final BaseFont REGULAR = font("IBMPlexSansArabic-Regular.ttf");
	private static final BaseFont HEAVY = font("IBMPlexSansArabic-Bold.ttf");
	private static final Font TITLE = new Font(HEAVY, 24, Font.NORMAL, INK);
	private static final Font TEXT = new Font(REGULAR, 11, Font.NORMAL, INK);
	private static final Font BOLD = new Font(HEAVY, 11, Font.NORMAL, INK);

	private Invoice() {
	}

	static String number(BookingRow booking) {
		return "CK-%d-%06d".formatted(booking.paidAt().atOffset(ZoneOffset.UTC).getYear(), booking.invoiceNumber());
	}

	static byte[] pdf(BookingRow booking, List<SeatRow> seats, List<SnackRow> snacks) {
		var formats = Formats.of(booking.language());
		String title = formats.text("invoice.title", number(booking));
		// Everything is in one table, because only tables can be written from right to left
		var table = new PdfPTable(new float[] { 3, 3, 2 });
		table.setWidthPercentage(100);
		table.setRunDirection(formats.isRtl() ? PdfWriter.RUN_DIRECTION_RTL : PdfWriter.RUN_DIRECTION_LTR);

		line(table, TITLE, "CinemaKo", 24);
		line(table, BOLD, title, 4);
		line(table, TEXT, label(formats, "invoice.date", formats.date(booking.paidAt())), 4);
		line(table, TEXT, label(formats, "invoice.customer", booking.email()), 4);
		line(table, TEXT, label(formats, "label.booking", booking.id()), 20);
		line(table, BOLD, booking.movieTitle(), 4);
		line(table, TEXT, formats.dayAndTime(booking.startsAt()), 4);
		line(table, TEXT, label(formats, "label.hall", booking.hallName()), 20);

		row(table, BOLD, formats.text("invoice.item"), formats.text("invoice.details"), formats.text("invoice.price"));
		seats.forEach(seat -> row(table, TEXT, formats.text("invoice.seat", seat.rowLabel() + seat.number()),
				formats.text("seat." + seat.type()), formats.price(seat.price())));
		snacks.forEach(snack -> row(table, TEXT, formats.snack(snack.name()),
				snack.points() > 0 ? formats.text("invoice.points", snack.points())
						: formats.price(snack.price()) + " × " + snack.quantity(),
				formats.price(snack.total())));
		if (booking.promoDiscount().signum() > 0) {
			row(table, TEXT, formats.text("invoice.promo"), booking.promoCode(), formats.price(booking.promoDiscount().negate()));
		}
		row(table, BOLD, formats.text("invoice.total"), "", formats.price(booking.total()));
		if (booking.giftCardAmount().signum() > 0) {
			row(table, TEXT, formats.text("invoice.giftCard"), "", formats.price(booking.giftCardAmount()));
			row(table, TEXT, formats.text("invoice.card"), "", formats.price(booking.total().subtract(booking.giftCardAmount())));
		}

		var pdf = new ByteArrayOutputStream();
		try (var document = new Document(PageSize.A4, 56, 56, 56, 56)) {
			PdfWriter.getInstance(document, pdf);
			document.addTitle(title);
			document.open();
			document.add(table);
		}
		return pdf.toByteArray();
	}

	private static String label(Formats formats, String key, Object value) {
		return formats.text("format.label", formats.text(key), value);
	}

	private static void line(PdfPTable table, Font font, String text, float spaceBelow) {
		var cell = new PdfPCell(new Phrase(text, font));
		cell.setBorder(Rectangle.NO_BORDER);
		cell.setColspan(3);
		cell.setPaddingBottom(spaceBelow);
		table.addCell(cell);
	}

	private static void row(PdfPTable table, Font font, String item, String details, String price) {
		cell(table, font, item, Element.ALIGN_LEFT);
		cell(table, font, details, Element.ALIGN_LEFT);
		cell(table, font, price, Element.ALIGN_RIGHT);
	}

	private static void cell(PdfPTable table, Font font, String text, int alignment) {
		var cell = new PdfPCell(new Phrase(text, font));
		cell.setBorder(Rectangle.BOTTOM);
		cell.setBorderColor(LINE);
		cell.setPaddingTop(8);
		cell.setPaddingBottom(8);
		cell.setHorizontalAlignment(alignment);
		table.addCell(cell);
	}

	private static BaseFont font(String file) {
		try (var stream = Invoice.class.getResourceAsStream("/fonts/" + file)) {
			return BaseFont.createFont(file, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, stream.readAllBytes(), null);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
