package com.cinema.booking;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.TimeUnit;

import com.cinema.booking.BookingEvent.Type;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reminds customers of a paid booking a day and two hours before it starts. */
@Service
class ReminderService {

	private static final Duration DAY = Duration.ofHours(24);
	private static final Duration TWO_HOURS = Duration.ofHours(2);

	private final JdbcClient db;
	private final ApplicationEventPublisher events;

	ReminderService(JdbcClient db, ApplicationEventPublisher events) {
		this.db = db;
		this.events = events;
	}

	@Scheduled(fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
	@Transactional
	void remind() {
		Instant now = Instant.now();
		// After a long stop, a reminder is late rather than lost, but never both at once
		remind("reminded_24h_at", now, TWO_HOURS, DAY, Type.REMINDER_24H);
		remind("reminded_2h_at", now, Duration.ZERO, TWO_HOURS, Type.REMINDER_2H);
	}

	/** Who paid after the reminder was due has just had the confirmation, so they don't get this one. */
	private void remind(String column, Instant now, Duration notBefore, Duration before, Type type) {
		db.sql("""
				UPDATE bookings b SET %1$s = :now FROM showtimes st
				WHERE st.id = b.showtime_id AND b.status = 'PAID' AND b.%1$s IS NULL
				  AND st.starts_at > :from AND st.starts_at <= :to
				  AND b.paid_at <= st.starts_at - :hours * INTERVAL '1 hour'
				RETURNING b.id
				""".formatted(column))
			.param("now", now.atOffset(ZoneOffset.UTC))
			.param("from", now.plus(notBefore).atOffset(ZoneOffset.UTC))
			.param("to", now.plus(before).atOffset(ZoneOffset.UTC))
			.param("hours", before.toHours())
			.query(Long.class)
			.list()
			.forEach(id -> events.publishEvent(new BookingEvent(id, type)));
	}

}
