package com.cinema.booking;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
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
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

/** The PDF attached to the confirmation email. */
// shortcut: the built-in PDF fonts only have Latin letters; embed a font before adding films with Arabic titles
final class Invoice {

	private static final Color INK = new Color(0x1c0f0f);
	private static final Color LINE = new Color(0xe0d2c4);
	private static final Font TITLE = new Font(Font.HELVETICA, 24, Font.BOLD, INK);
	private static final Font TEXT = new Font(Font.HELVETICA, 11, Font.NORMAL, INK);
	private static final Font BOLD = new Font(Font.HELVETICA, 11, Font.BOLD, INK);

	private Invoice() {
	}

	static String number(BookingRow booking) {
		return "CK-%d-%06d".formatted(booking.paidAt().atOffset(ZoneOffset.UTC).getYear(), booking.invoiceNumber());
	}

	static byte[] pdf(BookingRow booking, List<SeatRow> seats, List<SnackRow> snacks) {
		var pdf = new ByteArrayOutputStream();
		try (var document = new Document(PageSize.A4, 56, 56, 56, 56)) {
			PdfWriter.getInstance(document, pdf);
			document.addTitle("Invoice " + number(booking));
			document.open();
			document.add(new Paragraph("CinemaKo", TITLE));
			var heading = new Paragraph("Invoice " + number(booking), BOLD);
			heading.setSpacingBefore(24);
			document.add(heading);
			document.add(new Paragraph("Date: " + Formats.date(booking.paidAt()), TEXT));
			document.add(new Paragraph("Customer: " + booking.email(), TEXT));
			document.add(new Paragraph("Booking: " + booking.id(), TEXT));
			var showing = new Paragraph("%s, %s, %s".formatted(booking.movieTitle(),
					Formats.dayAndTime(booking.startsAt()), booking.hallName()), TEXT);
			showing.setSpacingBefore(16);
			document.add(showing);

			var lines = new PdfPTable(new float[] { 3, 3, 2 });
			lines.setWidthPercentage(100);
			lines.setSpacingBefore(16);
			row(lines, BOLD, "Item", "Details", "Price");
			seats.forEach(seat -> row(lines, TEXT, "Seat " + seat.rowLabel() + seat.number(),
					seat.type().name().charAt(0) + seat.type().name().substring(1).toLowerCase(),
					Formats.price(seat.price())));
			snacks.forEach(snack -> row(lines, TEXT, snack.name(),
					snack.points() > 0 ? "Paid with " + snack.points() + " points" : snack.quantity() + " x " + Formats.price(snack.price()),
					Formats.price(snack.total())));
			row(lines, BOLD, "Total paid", "", Formats.price(booking.total()));
			document.add(lines);
		}
		return pdf.toByteArray();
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

}
