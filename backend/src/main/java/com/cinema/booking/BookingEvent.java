package com.cinema.booking;

/** Something the customer gets an email about. Published inside the transaction, handled after it commits. */
record BookingEvent(Long bookingId, Type type) {

	enum Type { HELD, EXPIRED, PAYMENT_FAILED, PAID, REFUNDED, REMINDER_24H, REMINDER_2H, TICKET_USED }

}
