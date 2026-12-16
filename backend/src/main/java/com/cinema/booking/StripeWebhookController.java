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

	private static final String EXPIRED = "checkout.session.expired";
	private static final String PAYMENT_FAILED = "payment_intent.payment_failed";

	private final PaymentService payments;
	private final GiftCardService giftCards;
	private final String webhookSecret;

	StripeWebhookController(PaymentService payments, GiftCardService giftCards,
			@Value("${app.stripe-webhook-secret}") String webhookSecret) {
		// An empty or placeholder secret would let anyone forge a payment
		if (!webhookSecret.matches("whsec_\\w{16,}")) {
			throw new IllegalStateException("STRIPE_WEBHOOK_SECRET must be a real signing secret (whsec_...)");
		}
		this.payments = payments;
		this.giftCards = giftCards;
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
		// Neither: not created by this app, e.g. from "stripe trigger"
		if (metadata != null && metadata.get("booking_id") != null) {
			bookingEvent(event.getType(), Long.valueOf(metadata.get("booking_id")), object);
		}
		else if (metadata != null && metadata.get("gift_card_id") != null) {
			giftCardEvent(event.getType(), Long.valueOf(metadata.get("gift_card_id")), object);
		}
	}

	private void bookingEvent(String type, Long id, Object object) {
		if (type.equals(PAYMENT_FAILED)) {
			payments.paymentFailed(id);
		}
		else if (object instanceof Session session && isPaid(type, session)) {
			payments.paymentCompleted(id, session.getId(), session.getPaymentIntent());
		}
		else if (object instanceof Session session && type.equals(EXPIRED)) {
			payments.sessionExpired(id, session.getId());
		}
	}

	private void giftCardEvent(String type, Long id, Object object) {
		if (object instanceof Session session && isPaid(type, session)) {
			giftCards.paymentCompleted(id, session.getId());
		}
		else if (object instanceof Session session && type.equals(EXPIRED)) {
			giftCards.sessionExpired(id, session.getId());
		}
	}

	private static boolean isPaid(String type, Session session) {
		return type.equals("checkout.session.completed") && "paid".equals(session.getPaymentStatus());
	}

}
