package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.cinema.booking.BookingRepository.SeatRow;
import com.cinema.booking.BookingRepository.SnackRow;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.net.RequestOptions;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.param.checkout.SessionCreateParams.LineItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Every call to Stripe goes through here, so tests can replace it. */
@Component
class StripeGateway {

	record CheckoutSession(String id, String url) {
	}

	private static final Logger log = LoggerFactory.getLogger(StripeGateway.class);

	private static final String CURRENCY = "eur";

	private final StripeClient stripe;
	private final String frontendUrl;

	@Autowired
	StripeGateway(@Value("${app.stripe-secret-key}") String secretKey,
			@Value("${app.frontend-url}") String frontendUrl) {
		this(testModeClient(secretKey), frontendUrl);
	}

	StripeGateway(StripeClient stripe, String frontendUrl) {
		this.stripe = stripe;
		this.frontendUrl = frontendUrl;
	}

	private static StripeClient testModeClient(String secretKey) {
		if (!secretKey.startsWith("sk_test_") && !secretKey.startsWith("rk_test_")) {
			throw new IllegalStateException("STRIPE_SECRET_KEY must be a test mode key (sk_test_...)");
		}
		return StripeClient.builder().setApiKey(secretKey).setConnectTimeout(5_000).setReadTimeout(20_000).build();
	}

	CheckoutSession createSession(Long bookingId, String movieTitle, List<SeatRow> seats, List<SnackRow> snacks,
			Instant expiresAt) {
		var params = SessionCreateParams.builder()
			.setMode(SessionCreateParams.Mode.PAYMENT)
			// Card only: other methods can confirm days later, long after the hold is gone
			.addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)
			.setExpiresAt(expiresAt.getEpochSecond())
			.putMetadata("booking_id", bookingId.toString())
			// Again on the payment, because a declined card is reported for the payment and not for the session
			.setPaymentIntentData(SessionCreateParams.PaymentIntentData.builder()
				.putMetadata("booking_id", bookingId.toString())
				.build())
			.setSuccessUrl(frontendUrl + "/bookings/" + bookingId + "/success")
			.setCancelUrl(frontendUrl + "/checkout/" + bookingId)
			.addAllLineItem(seats.stream().map(seat -> lineItem(movieTitle, seat)).toList())
			.addAllLineItem(snacks.stream().filter(snack -> snack.points() == 0)
				.map(snack -> lineItem(snack.name(), snack.price(), snack.quantity())).toList())
			.build();
		try {
			var session = stripe.v1().checkout().sessions().create(params);
			return new CheckoutSession(session.getId(), session.getUrl());
		}
		catch (StripeException e) {
			throw unavailable("create a session", bookingId, e);
		}
	}

	/** The payment page of an open session, or null once it is paid or expired. */
	String findOpenUrl(Long bookingId, String sessionId) {
		try {
			var session = stripe.v1().checkout().sessions().retrieve(sessionId);
			return "open".equals(session.getStatus()) ? session.getUrl() : null;
		}
		catch (StripeException e) {
			throw unavailable("read a session", bookingId, e);
		}
	}

	void refund(Long bookingId, String paymentIntentId) {
		var params = RefundCreateParams.builder().setPaymentIntent(paymentIntentId).build();
		// The key makes a retry return the first refund instead of creating another
		var options = RequestOptions.builder().setIdempotencyKey("refund-booking-" + bookingId).build();
		try {
			stripe.v1().refunds().create(params, options);
		}
		catch (StripeException e) {
			throw unavailable("refund", bookingId, e);
		}
	}

	private static LineItem lineItem(String movieTitle, SeatRow seat) {
		String name = "%s, seat %s%d (%s)".formatted(movieTitle, seat.rowLabel(), seat.number(),
				seat.type().name().toLowerCase());
		return lineItem(name, seat.price(), 1);
	}

	private static LineItem lineItem(String name, BigDecimal price, long quantity) {
		return LineItem.builder()
			.setQuantity(quantity)
			.setPriceData(LineItem.PriceData.builder()
				.setCurrency(CURRENCY)
				.setUnitAmount(price.movePointRight(2).longValueExact())
				.setProductData(LineItem.PriceData.ProductData.builder().setName(name).build())
				.build())
			.build();
	}

	private static ResponseStatusException unavailable(String action, Long bookingId, StripeException e) {
		log.error("Stripe could not {} for booking {}", action, bookingId, e);
		return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The payment provider could not handle this, try again");
	}

}
