package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.cinema.auth.AccountDeleted;
import com.cinema.auth.User.Language;
import com.cinema.auth.UserRepository;
import com.cinema.mail.Email;
import com.cinema.mail.Email.Detail;
import com.cinema.mail.Email.Link;
import com.cinema.mail.Formats;
import com.cinema.mail.Mailer;
import jakarta.mail.MessagingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

/** Buying gift cards. Spending them is in DiscountService. */
@Service
@Transactional
class GiftCardService {

	/** One the user bought, without its code. paidAt is null until Stripe confirms the payment. */
	record Bought(Long id, BigDecimal amount, String recipientEmail, Instant paidAt) {
	}

	record GiftCardPaid(Long id) {
	}

	private record Sent(String code, BigDecimal amount, String recipientEmail, String message, String buyerEmail, String buyerName,
			Language language) {
	}

	/** The only amounts on sale, so the browser can't send another price. */
	static final List<BigDecimal> AMOUNTS = List.of(new BigDecimal("20"), new BigDecimal("50"), new BigDecimal("100"), new BigDecimal("200"));

	private static final Logger log = LoggerFactory.getLogger(GiftCardService.class);
	private static final Duration SESSION = Duration.ofMinutes(31); // Stripe wants at least 30

	private final UserRepository users;
	private final StripeGateway stripe;
	private final Mailer mailer;
	private final JdbcClient db;
	private final ApplicationEventPublisher events;
	private final String frontendUrl;

	GiftCardService(UserRepository users, StripeGateway stripe, Mailer mailer, JdbcClient db, ApplicationEventPublisher events,
			@Value("${app.frontend-url}") String frontendUrl) {
		this.users = users;
		this.stripe = stripe;
		this.mailer = mailer;
		this.db = db;
		this.events = events;
		this.frontendUrl = frontendUrl;
	}

	/** Returns the URL of the payment page. */
	String buy(Long userId, BigDecimal amount, String recipientEmail, String message) {
		users.requireVerifiedEmail(userId);
		var onSale = AMOUNTS.stream().filter(candidate -> candidate.compareTo(amount) == 0).findFirst()
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose one of the amounts on the page"));
		Long id = db.sql("INSERT INTO gift_cards (buyer_id, amount, recipient_email, message) VALUES (?, ?, ?, ?) RETURNING id")
			.params(userId, onSale, recipientEmail, message).query(Long.class).single();
		var session = stripe.createGiftCardSession(id, onSale, Instant.now().plus(SESSION));
		db.sql("UPDATE gift_cards SET stripe_session_id = ? WHERE id = ?").params(session.id(), id).update();
		return session.url();
	}

	List<Bought> findBought(Long userId) {
		return db.sql("SELECT id, amount, recipient_email, paid_at FROM gift_cards WHERE buyer_id = ? ORDER BY id DESC")
			.param(userId).query(Bought.class).list();
	}

	/** Safe to call again for the same session: only the first call finds a card that isn't paid. */
	void paymentCompleted(Long id, String sessionId) {
		String code = "GIFT-" + PaymentService.randomCode(4) + "-" + PaymentService.randomCode(4) + "-" + PaymentService.randomCode(4);
		int paid = db.sql("UPDATE gift_cards SET code = ?, paid_at = now() WHERE id = ? AND stripe_session_id = ? AND paid_at IS NULL")
			.params(code, id, sessionId).update();
		if (paid == 0) {
			log.info("Gift card {} was already handled, or session {} isn't its own", id, sessionId);
			return;
		}
		events.publishEvent(new GiftCardPaid(id));
	}

	void sessionExpired(Long id, String sessionId) {
		db.sql("DELETE FROM gift_cards WHERE id = ? AND stripe_session_id = ? AND paid_at IS NULL").params(id, sessionId).update();
	}

	/** Paid cards keep working, but without the address and the message. */
	@EventListener
	void accountDeleted(AccountDeleted event) {
		db.sql("UPDATE gift_cards SET recipient_email = NULL, message = NULL WHERE buyer_id = ?").param(event.userId()).update();
	}

	/** The code goes to the recipient, and to the buyer too, in case the address was mistyped. */
	@Async
	@TransactionalEventListener
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void send(GiftCardPaid event) throws MessagingException {
		var card = db.sql("""
				SELECT g.code, g.amount, g.recipient_email, g.message, u.email AS buyer_email, u.name AS buyer_name, u.language
				FROM gift_cards g JOIN users u ON u.id = g.buyer_id WHERE g.id = ?
				""").param(event.id()).query(Sent.class).single();
		if (card.recipientEmail() == null) {
			return;
		}
		var formats = Formats.of(card.language());
		mailer.send(email(formats, card, card.buyerEmail(), "giftBought", card.recipientEmail()));
		mailer.send(email(formats, card, card.recipientEmail(), "gift", card.buyerName() == null ? card.buyerEmail() : card.buyerName()));
	}

	private Email email(Formats formats, Sent card, String to, String texts, String name) {
		var details = new ArrayList<Detail>();
		details.add(new Detail(formats.text("label.giftCode"), card.code()));
		details.add(new Detail(formats.text("label.amount"), formats.price(card.amount())));
		if (card.message() != null) {
			details.add(new Detail(formats.text("label.message"), card.message()));
		}
		String heading = formats.text(texts + ".heading");
		return new Email(to, formats, heading, heading, List.of(formats.text(texts + ".text", name), formats.text("gift.how")), details,
				new Link(formats.text("gift.link"), frontendUrl + "/movies"));
	}

}
