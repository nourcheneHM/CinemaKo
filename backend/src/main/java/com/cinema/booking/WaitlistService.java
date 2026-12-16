package com.cinema.booking;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.cinema.auth.AccountDeleted;
import com.cinema.auth.UserRepository;
import com.cinema.catalog.ShowtimeRepository;
import com.cinema.mail.Email;
import com.cinema.mail.Email.Detail;
import com.cinema.mail.Email.Link;
import com.cinema.mail.Formats;
import com.cinema.mail.Mailer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

@Service
class WaitlistService {

	/** The entries that were just told, in queue order. */
	record SeatsFreed(List<Long> entryIds) {
	}

	/** How long a free seat counts as offered to the person we told, before the next one hears about it too. */
	static final Duration HEAD_START = Duration.ofMinutes(15);

	private static final Logger log = LoggerFactory.getLogger(WaitlistService.class);

	private final WaitlistRepository waitlist;
	private final ShowtimeRepository showtimes;
	private final UserRepository users;
	private final Mailer mailer;
	private final ApplicationEventPublisher events;
	private final String frontendUrl;

	WaitlistService(WaitlistRepository waitlist, ShowtimeRepository showtimes, UserRepository users, Mailer mailer,
			ApplicationEventPublisher events, @Value("${app.frontend-url}") String frontendUrl) {
		this.waitlist = waitlist;
		this.showtimes = showtimes;
		this.users = users;
		this.mailer = mailer;
		this.events = events;
		this.frontendUrl = frontendUrl;
	}

	/** Joining twice keeps the place. Joining again after an email starts at the end. */
	@Transactional
	void join(Long showtimeId, Long userId) {
		users.requireVerifiedEmail(userId);
		Instant now = Instant.now();
		var showtime = showtimes.findById(showtimeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (!showtime.getStartsAt().isAfter(now)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This showtime has already started");
		}
		if (waitlist.countFreeSeats(showtimeId, now) > 0) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "There are free seats, so you can book right away");
		}
		var entry = waitlist.findByShowtimeIdAndUserId(showtimeId, userId);
		if (entry.isPresent() && entry.get().getNotifiedAt() == null) {
			return;
		}
		waitlist.leave(showtimeId, userId);
		waitlist.save(new WaitlistEntry(showtimeId, userId));
	}

	@Transactional
	void leave(Long showtimeId, Long userId) {
		waitlist.leave(showtimeId, userId);
	}

	@EventListener
	@Transactional
	void accountDeleted(AccountDeleted event) {
		waitlist.deleteByUser(event.userId());
	}

	/** Looks at the free seats themselves, so it doesn't matter why a seat became free. */
	@Scheduled(fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
	@Transactional
	void tellNext() {
		waitlist.lock();
		Instant now = Instant.now();
		var told = waitlist.tellNext(now, now.minus(HEAD_START));
		if (!told.isEmpty()) {
			events.publishEvent(new SeatsFreed(told));
		}
	}

	/** One after the other, so the first in the queue hears it first. */
	@Async
	@TransactionalEventListener
	void send(SeatsFreed freed) {
		for (Long id : freed.entryIds()) {
			var offer = waitlist.findOffer(id);
			if (offer == null) {
				continue; // left in the meantime
			}
			var formats = Formats.of(offer.language());
			String heading = formats.text("waitlist.heading");
			try {
				mailer.send(new Email(offer.email(), formats, formats.text("format.label", heading, offer.movieTitle()), heading,
						List.of(formats.text("waitlist.text")),
						List.of(new Detail(formats.text(offer.isEvent() ? "label.event" : "label.film"), offer.movieTitle()),
								new Detail(formats.text("label.when"), formats.dayAndTime(offer.startsAt())),
								new Detail(formats.text("label.hall"), offer.hallName())),
						new Link(formats.text("waitlist.link"), frontendUrl + "/movies/" + offer.movieId() + "/showtimes/" + offer.showtimeId())));
			}
			catch (Exception e) {
				log.error("Could not tell waitlist entry {} about a free seat", id, e); // the others still get theirs
			}
		}
	}

}
