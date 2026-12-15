package com.cinema.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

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

	protected Booking() {
	}

	/** A new hold. */
	Booking(Long userId, Long showtimeId, Instant holdExpiresAt, List<BookedSeat> seats) {
		this.userId = userId;
		this.showtimeId = showtimeId;
		this.status = Status.HELD;
		this.holdExpiresAt = holdExpiresAt;
		this.seats = seats;
		this.total = seats.stream().map(BookedSeat::price).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	void startCheckout(String stripeSessionId, Instant holdExpiresAt) {
		this.stripeSessionId = stripeSessionId;
		this.holdExpiresAt = holdExpiresAt;
	}

	void pay(long invoiceNumber, Instant paidAt) {
		this.status = Status.PAID;
		this.invoiceNumber = invoiceNumber;
		this.paidAt = paidAt;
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
