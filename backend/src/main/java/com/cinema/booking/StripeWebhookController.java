package com.cinema.booking;

import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.MetadataStore;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class StripeWebhookController {

	private static final String PAYMENT_FAILED = "payment_intent.payment_failed";

	private final PaymentService payments;
	private final String webhookSecret;

	StripeWebhookController(PaymentService payments, @Value("${app.stripe-webhook-secret}") String webhookSecret) {
		// An empty or placeholder secret would let anyone forge a payment
		if (!webhookSecret.matches("whsec_\\w{16,}")) {
			throw new IllegalStateException("STRIPE_WEBHOOK_SECRET must be a real signing secret (whsec_...)");
		}
		this.payments = payments;
		this.webhookSecret = webhookSecret;
	}

	@PostMapping("/api/stripe/webhook")
	void receive(@RequestBody String payload, @RequestHeader("Stripe-Signature") String signature)
			throws EventDataObjectDeserializationException {
		com.stripe.model.Event event;
		try {
			event = Webhook.constructEvent(payload, signature, webhookSecret);
		}
		catch (SignatureVerificationException e) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid signature");
		}
		if (!event.getType().startsWith("checkout.session.") && !event.getType().equals(PAYMENT_FAILED)) {
			return;
		}
		// "Unsafe" only means the account may use another API version; the fields read here exist in all of them
		var object = event.getDataObjectDeserializer().deserializeUnsafe();
		var metadata = ((MetadataStore<?>) object).getMetadata();
		String bookingId = metadata == null ? null : metadata.get("booking_id");
		if (bookingId == null) {
			return; // not created by this app, e.g. from "stripe trigger"
		}
		switch (event.getType()) {
			case "checkout.session.completed" -> {
				var session = (Session) object;
				if ("paid".equals(session.getPaymentStatus())) {
					payments.paymentCompleted(Long.valueOf(bookingId), session.getId(), session.getPaymentIntent());
				}
			}
			case "checkout.session.expired" -> payments.sessionExpired(Long.valueOf(bookingId), ((Session) object).getId());
			case PAYMENT_FAILED -> payments.paymentFailed(Long.valueOf(bookingId));
			default -> {
			}
		}
	}

}
