package com.cinema.booking;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.cinema.mail.Formats;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Promo codes and gift cards on a held booking: at most one of each. Uses and balances aren't stored: they are counted
 * from the HELD and PAID bookings, so a hold that ends or a refund gives them back. The row of the code is locked
 * before counting, so two bookings can't both take the last use or the same money.
 */
@Service
@Transactional
class DiscountService {

	/** Either percent or amount. uses doesn't count bookings that ended without a payment. */
	record PromoCode(Long id, String code, Integer percent, BigDecimal amount, LocalDate expiresOn, Integer maxUses, long uses) {

		BigDecimal discount(BigDecimal price) {
			var discount = percent == null ? amount
					: price.multiply(BigDecimal.valueOf(percent)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
			// A rest too small for a card payment is free
			return price.subtract(discount).compareTo(SMALLEST_PAYMENT) < 0 ? price : discount;
		}

	}

	/** Stripe refuses to charge less. */
	static final BigDecimal SMALLEST_PAYMENT = new BigDecimal("0.50");

	private static final String PROMO = """
			SELECT p.*, (SELECT count(*) FROM bookings b WHERE b.promo_code_id = p.id AND b.status IN ('HELD', 'PAID')
			    AND b.id <> :exceptBooking) AS uses
			FROM promo_codes p
			""";

	private final BookingRepository bookings;
	private final JdbcClient db;

	DiscountService(BookingRepository bookings, JdbcClient db) {
		this.bookings = bookings;
		this.db = db;
	}

	/** typed is a promo code or the code of a gift card. It replaces another one of the same kind. */
	void apply(Long bookingId, Long userId, String typed) {
		var booking = findOpen(bookingId, userId);
		String code = typed.strip().toUpperCase(Locale.ROOT);
		var promo = findId("promo_codes", code);
		if (promo.isPresent()) {
			checkUsable(lockPromo(promo.get(), bookingId));
			update(booking, promo.get(), booking.getGiftCardId());
			return;
		}
		Long giftCard = findId("gift_cards", code)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "We don't know this code"));
		if (lockBalance(giftCard, bookingId).signum() == 0) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "There is nothing left on this gift card");
		}
		update(booking, booking.getPromoCodeId(), giftCard);
	}

	void removeAll(Long bookingId, Long userId) {
		update(findOpen(bookingId, userId), null, null);
	}

	/** Call this whenever the price of what is ordered has changed. */
	void update(Booking booking) {
		update(booking, booking.getPromoCodeId(), booking.getGiftCardId());
	}

	private void update(Booking booking, Long promoId, Long giftCardId) {
		var promo = promoId == null ? null : lockPromo(promoId, booking.getId());
		var discount = promo == null ? BigDecimal.ZERO : promo.discount(booking.subtotal());
		var total = booking.subtotal().subtract(discount);
		var fromGiftCard = giftCardId == null ? BigDecimal.ZERO : lockBalance(giftCardId, booking.getId()).min(total);
		var rest = total.subtract(fromGiftCard);
		if (rest.signum() > 0 && rest.compareTo(SMALLEST_PAYMENT) < 0) {
			fromGiftCard = total.subtract(SMALLEST_PAYMENT).max(BigDecimal.ZERO);
		}
		booking.setDiscounts(promoId, promo == null ? null : promo.code(), discount, giftCardId, fromGiftCard);
	}

	private Booking findOpen(Long bookingId, Long userId) {
		var booking = bookings.findLockedById(bookingId)
			.filter(found -> found.getUserId().equals(userId))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		booking.requireOpen();
		return booking;
	}

	private static void checkUsable(PromoCode promo) {
		if (promo.expiresOn() != null && promo.expiresOn().isBefore(LocalDate.now(Formats.ZONE))) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This code has expired");
		}
		if (promo.maxUses() != null && promo.uses() >= promo.maxUses()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This code has been used up");
		}
	}

	private Optional<Long> findId(String table, String code) {
		return db.sql("SELECT id FROM " + table + " WHERE code = ?").param(code).query(Long.class).optional();
	}

	// Both count in a second statement: the first may have waited for the lock, and would count what was there before
	private PromoCode lockPromo(Long id, Long exceptBooking) {
		db.sql("SELECT id FROM promo_codes WHERE id = ? FOR UPDATE").param(id).query(Long.class).single();
		return findPromoCode(id, exceptBooking);
	}

	private BigDecimal lockBalance(Long id, Long exceptBooking) {
		var amount = db.sql("SELECT amount FROM gift_cards WHERE id = ? FOR UPDATE").param(id).query(BigDecimal.class).single();
		return amount.subtract(db.sql("""
				SELECT coalesce(sum(gift_card_amount), 0) FROM bookings
				WHERE gift_card_id = ? AND status IN ('HELD', 'PAID') AND id <> ?
				""").params(id, exceptBooking).query(BigDecimal.class).single());
	}

	private PromoCode findPromoCode(Long id, Long exceptBooking) {
		return db.sql(PROMO + "WHERE p.id = :id").param("exceptBooking", exceptBooking).param("id", id).query(PromoCode.class).single();
	}

	// For the admin area

	List<PromoCode> findPromoCodes() {
		return db.sql(PROMO + "ORDER BY p.id DESC").param("exceptBooking", 0).query(PromoCode.class).list();
	}

	/** id is null for a new one. */
	PromoCode savePromoCode(Long id, String code, Integer percent, BigDecimal amount, LocalDate expiresOn, Integer maxUses) {
		Long saved = db.sql(id == null
				? "INSERT INTO promo_codes (code, percent, amount, expires_on, max_uses) VALUES (:code, :percent, :amount, :expiresOn, :maxUses) RETURNING id"
				: "UPDATE promo_codes SET code = :code, percent = :percent, amount = :amount, expires_on = :expiresOn, max_uses = :maxUses WHERE id = :id RETURNING id")
			.param("id", id)
			.param("code", code.toUpperCase(Locale.ROOT))
			.param("percent", percent, Types.INTEGER)
			.param("amount", amount, Types.NUMERIC)
			.param("expiresOn", expiresOn, Types.DATE)
			.param("maxUses", maxUses, Types.INTEGER)
			.query(Long.class).optional()
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		return findPromoCode(saved, 0L);
	}

	/** Paid bookings keep their discount. */
	void deletePromoCode(Long id) {
		if (db.sql("DELETE FROM promo_codes WHERE id = ?").param(id).update() == 0) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
	}

}
