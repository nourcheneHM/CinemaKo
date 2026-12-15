package com.cinema.booking;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.imageio.ImageIO;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;

import org.springframework.stereotype.Component;

/** Ticket token: booking id (8 bytes) followed by its HMAC (32 bytes), in URL-safe base64. */
@Component
class TicketTokens {

	private static final int LENGTH = 8 + 32;
	private static final int QR_PIXELS = 300;

	private final SecretKey key;

	TicketTokens(SecretKey key) {
		this.key = key;
	}

	String create(Long bookingId) {
		byte[] token = ByteBuffer.allocate(LENGTH).putLong(bookingId).put(sign(bookingId)).array();
		return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
	}

	byte[] qrPng(Long bookingId) {
		try {
			var matrix = new QRCodeWriter().encode(create(bookingId), BarcodeFormat.QR_CODE, QR_PIXELS, QR_PIXELS);
			var image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
			for (int x = 0; x < matrix.getWidth(); x++) {
				for (int y = 0; y < matrix.getHeight(); y++) {
					image.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xFFFFFF);
				}
			}
			var png = new ByteArrayOutputStream();
			ImageIO.write(image, "png", png);
			return png.toByteArray();
		}
		catch (WriterException e) {
			throw new IllegalStateException(e);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** The booking id, or empty if the token wasn't made by this server. */
	Optional<Long> verify(String token) {
		byte[] bytes;
		try {
			bytes = Base64.getUrlDecoder().decode(token);
		}
		catch (IllegalArgumentException e) {
			return Optional.empty();
		}
		if (bytes.length != LENGTH) {
			return Optional.empty();
		}
		var buffer = ByteBuffer.wrap(bytes);
		long bookingId = buffer.getLong();
		byte[] signature = new byte[32];
		buffer.get(signature);
		return MessageDigest.isEqual(signature, sign(bookingId)) ? Optional.of(bookingId) : Optional.empty();
	}

	private byte[] sign(long bookingId) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(key);
			// The prefix keeps these signatures separate from the login tokens signed with the same key
			return mac.doFinal(("ticket:" + bookingId).getBytes(StandardCharsets.UTF_8));
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

}
