package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "bookings")
class Booking {

	enum Status { HELD, PAID, CANCELLED, REFUNDED }

	@Embeddable
	record BookedSeat(Long showtimeId, Long seatId, BigDecimal price) {
	}

	/** Name and price as ordered. A snack paid with points has price 0. */
	@Embeddable
	record BookedSnack(Long snackId, String name, BigDecimal price, int quantity, int points) {
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long userId;

	private Long showtimeId;

	@Enumerated(EnumType.STRING)
	private Status status;

	private Instant holdExpiresAt;

	private BigDecimal total;

	private String stripeSessionId;

	private Instant ticketUsedAt;

	private Long invoiceNumber;

	private Instant paidAt;

	private Instant paymentFailedAt;

	@ElementCollection
	@CollectionTable(name = "booking_seats", joinColumns = @JoinColumn(name = "booking_id"))
	private List<BookedSeat> seats;

	@ElementCollection
	@CollectionTable(name = "booking_snacks", joinColumns = @JoinColumn(name = "booking_id"))
	private List<BookedSnack> snacks;

	private String pickupCode;

	private Instant snacksCollectedAt;

	protected Booking() {
	}

	/** A new hold. */
	Booking(Long userId, Long showtimeId, Instant holdExpiresAt, List<BookedSeat> seats) {
		this.userId = userId;
		this.showtimeId = showtimeId;
		this.status = Status.HELD;
		this.holdExpiresAt = holdExpiresAt;
		this.seats = seats;
		this.snacks = List.of();
		updateTotal();
	}

	void order(List<BookedSnack> snacks) {
		this.snacks = snacks;
		updateTotal();
	}

	private void updateTotal() {
		total = Stream.concat(seats.stream().map(BookedSeat::price),
				snacks.stream().map(snack -> snack.price().multiply(BigDecimal.valueOf(snack.quantity()))))
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	void startCheckout(String stripeSessionId, Instant holdExpiresAt) {
		this.stripeSessionId = stripeSessionId;
		this.holdExpiresAt = holdExpiresAt;
	}

	/** pickupCode is only kept when there are snacks to pick up. */
	void pay(long invoiceNumber, Instant paidAt, String pickupCode) {
		this.status = Status.PAID;
		this.invoiceNumber = invoiceNumber;
		this.paidAt = paidAt;
		this.pickupCode = snacks.isEmpty() ? null : pickupCode;
	}

	Long getId() {
		return id;
	}

	Long getUserId() {
		return userId;
	}

	Status getStatus() {
		return status;
	}

	void setStatus(Status status) {
		this.status = status;
	}

	String getStripeSessionId() {
		return stripeSessionId;
	}

	Instant getHoldExpiresAt() {
		return holdExpiresAt;
	}

	Instant getPaymentFailedAt() {
		return paymentFailedAt;
	}

	void setPaymentFailedAt(Instant paymentFailedAt) {
		this.paymentFailedAt = paymentFailedAt;
	}

	BigDecimal getTotal() {
		return total;
	}

}
