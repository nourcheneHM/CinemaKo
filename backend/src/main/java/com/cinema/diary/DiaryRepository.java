package com.cinema.diary;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import com.cinema.auth.User.Language;
import com.cinema.mail.Formats;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Plain SQL, because the calendar is one list out of four different tables. */
@Repository
class DiaryRepository {

	enum Kind { BOOKING, EVENT, HIRE, WAITLIST, WATCHLIST }

	/**
	 * One plan. id is that of the booking, hall request, waitlist place or film. people is the number of seats or guests.
	 * position is the place in the waitlist, null once they were told about a free seat. A WATCHLIST item has no hall and
	 * no end: startsAt only gives its day. A HIRE has no film.
	 */
	record CalendarItem(Kind kind, Long id, Instant startsAt, Instant endsAt, String hallName, Integer people, boolean snacks,
			String pickupCode, Instant snacksCollectedAt, Instant ticketUsedAt, Integer position, Long showtimeId, Long movieId,
			String title, String posterUrl, String trailerUrl, Long posterImageId, Long backdropImageId) {
	}

	/** A showing they paid for that has ended. stars is their own rating, or null. */
	record SeenFilm(Long showtimeId, Instant startsAt, String hallName, boolean snacks, Integer stars, String genre,
			int durationMinutes, Long movieId, String title, String posterUrl, String trailerUrl, Long posterImageId,
			Long backdropImageId) {
	}

	/** genre is the reason: one of those they watch most. */
	record Suggestion(Long showtimeId, Instant startsAt, String hallName, String genre, Long movieId, String title, String posterUrl,
			String trailerUrl, Long posterImageId, Long backdropImageId) {
	}

	record Subscriber(Long id, Language language) {
	}

	private static final String FILM = """
			m.id AS movie_id, m.title, m.poster_url, m.trailer_url,
			(SELECT i.id FROM movie_images i WHERE i.movie_id = m.id AND i.kind = 'POSTER') AS poster_image_id,
			(SELECT i.id FROM movie_images i WHERE i.movie_id = m.id AND i.kind = 'BACKDROP') AS backdrop_image_id
			""";

	private static final String ENDS_AT = "st.starts_at + m.duration_minutes * INTERVAL '1 minute'";
	private static final String SHOWING = " JOIN showtimes st ON st.id = %s.showtime_id JOIN movies m ON m.id = st.movie_id JOIN halls h ON h.id = st.hall_id ";
	private static final String HAS_SNACKS = "EXISTS (SELECT 1 FROM booking_snacks s WHERE s.booking_id = b.id)";

	private final JdbcClient db;

	DiaryRepository(JdbcClient db) {
		this.db = db;
	}

	/** Everything of this user that starts from from, and before to. */
	List<CalendarItem> findCalendar(Long userId, Instant from, Instant to) {
		return db.sql("""
				SELECT * FROM (
				SELECT CASE WHEN m.event_id IS NULL THEN 'BOOKING' ELSE 'EVENT' END AS kind, b.id, st.starts_at, """ + ENDS_AT + """
				 AS ends_at, h.name AS hall_name,
				    (SELECT count(*) FROM booking_seats bs WHERE bs.booking_id = b.id) AS people, """ + HAS_SNACKS + """
				 AS snacks, b.pickup_code, b.snacks_collected_at, b.ticket_used_at, CAST(NULL AS BIGINT) AS position, st.id AS showtime_id,
				""" + FILM + " FROM bookings b" + SHOWING.formatted("b") + """
				WHERE b.user_id = :userId AND b.status = 'PAID'
				UNION ALL
				SELECT 'WAITLIST', w.id, st.starts_at, """ + ENDS_AT + """
				, h.name, NULL, FALSE, NULL, NULL, NULL,
				    CASE WHEN w.notified_at IS NULL THEN (SELECT count(*) FROM waitlist o
				        WHERE o.showtime_id = w.showtime_id AND o.notified_at IS NULL AND o.id <= w.id) END, st.id,
				""" + FILM + " FROM waitlist w" + SHOWING.formatted("w") + """
				WHERE w.user_id = :userId AND st.starts_at > now()
				    AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.user_id = w.user_id AND b.showtime_id = st.id AND b.status = 'PAID')
				UNION ALL
				SELECT 'HIRE', r.id, r.starts_at, r.ends_at, h.name, r.guest_count, FALSE, NULL, NULL, NULL, NULL, NULL,
				    NULL, NULL, NULL, NULL, NULL, NULL
				FROM hall_requests r JOIN halls h ON h.id = r.hall_id WHERE r.user_id = :userId AND r.status = 'APPROVED'
				UNION ALL
				-- Noon keeps it on the release day in other time zones too
				SELECT 'WATCHLIST', m.id, (m.release_date + TIME '12:00') AT TIME ZONE :zone, NULL, NULL, NULL, FALSE, NULL, NULL, NULL, NULL, NULL,
				""" + FILM + """
				FROM film_notes n JOIN movies m ON m.id = n.movie_id
				WHERE n.user_id = :userId AND n.on_watchlist AND m.release_date IS NOT NULL
				) plans WHERE starts_at >= :from AND starts_at < :to ORDER BY starts_at, kind, id
				""")
			.param("userId", userId)
			.param("zone", Formats.ZONE.getId())
			.param("from", from.atOffset(ZoneOffset.UTC))
			.param("to", to.atOffset(ZoneOffset.UTC))
			.query(CalendarItem.class)
			.list();
	}

	/** Newest first, once per showing however many bookings they had for it. */
	List<SeenFilm> findSeen(Long userId) {
		return db.sql("SELECT st.id AS showtime_id, st.starts_at, h.name AS hall_name, bool_or(" + HAS_SNACKS + """
				) AS snacks,
				    n.stars, m.genre, m.duration_minutes,
				""" + FILM + " FROM bookings b" + SHOWING.formatted("b") + """
				LEFT JOIN film_notes n ON n.user_id = b.user_id AND n.movie_id = m.id
				WHERE b.user_id = :userId AND b.status = 'PAID' AND m.event_id IS NULL AND """ + " " + ENDS_AT + """
				 <= now()
				GROUP BY st.id, h.id, m.id, n.stars ORDER BY st.starts_at DESC
				""")
			.param("userId", userId)
			.query(SeenFilm.class)
			.list();
	}

	/**
	 * Showings from 17:00 in the next 7 days, on evenings without a paid booking or an approved hire. Only films they have
	 * no ticket for, in the genres they have seen, with a free seat. Films they haven't seen come first, then the most watched genre, then the date.
	 */
	List<Suggestion> findFreeEvenings(Long userId) {
		return db.sql("""
				WITH genres AS (
				    SELECT m.genre, count(DISTINCT st.id) AS seen
				    FROM bookings b""" + SHOWING.formatted("b") + """
				    WHERE b.user_id = :userId AND b.status = 'PAID' AND m.event_id IS NULL AND """ + " " + ENDS_AT + """
				 <= now() GROUP BY m.genre
				), plans AS (
				    SELECT st.starts_at, """ + " " + ENDS_AT + """
				 AS ends_at FROM bookings b""" + SHOWING.formatted("b") + """
				    WHERE b.user_id = :userId AND b.status = 'PAID'
				    UNION ALL
				    SELECT starts_at, ends_at FROM hall_requests WHERE user_id = :userId AND status = 'APPROVED'
				), evenings AS (
				    SELECT st.*, (date_trunc('day', starts_at AT TIME ZONE :zone) + TIME '17:00') AT TIME ZONE :zone AS evening FROM showtimes st
				    WHERE starts_at > now() AND starts_at < now() + INTERVAL '7 days'
				)
				SELECT st.id AS showtime_id, st.starts_at, h.name AS hall_name, m.genre,
				""" + FILM + """
				FROM evenings st JOIN movies m ON m.id = st.movie_id JOIN halls h ON h.id = st.hall_id JOIN genres g ON g.genre = m.genre
				WHERE m.event_id IS NULL AND st.starts_at >= st.evening
				    -- Until 2 in the morning
				    AND NOT EXISTS (SELECT 1 FROM plans p WHERE p.ends_at > st.evening AND p.starts_at < st.evening + INTERVAL '9 hours')
				    AND NOT EXISTS (SELECT 1 FROM bookings b JOIN showtimes other ON other.id = b.showtime_id
				        WHERE b.user_id = :userId AND b.status = 'PAID' AND other.movie_id = m.id AND other.starts_at > now())
				    AND EXISTS (SELECT 1 FROM seats s WHERE s.hall_id = st.hall_id
				        AND NOT EXISTS (SELECT 1 FROM booking_seats bs WHERE bs.showtime_id = st.id AND bs.seat_id = s.id))
				ORDER BY EXISTS (SELECT 1 FROM bookings b JOIN showtimes other ON other.id = b.showtime_id
				    WHERE b.user_id = :userId AND b.status = 'PAID' AND other.movie_id = m.id), g.seen DESC, st.starts_at, st.id
				""")
			.param("userId", userId)
			.param("zone", Formats.ZONE.getId())
			.query(Suggestion.class)
			.list();
	}

	/** Returns 0 unless they have seen the film. */
	int rate(Long userId, Long movieId, int stars) {
		return db.sql("""
				INSERT INTO film_notes (user_id, movie_id, stars)
				SELECT DISTINCT b.user_id, m.id, CAST(:stars AS INT)
				FROM bookings b""" + SHOWING.formatted("b") + """
				WHERE b.user_id = :userId AND b.status = 'PAID' AND m.id = :movieId AND m.event_id IS NULL AND """ + " " + ENDS_AT + """
				 <= now()
				ON CONFLICT (user_id, movie_id) DO UPDATE SET stars = excluded.stars
				""").param("userId", userId).param("movieId", movieId).param("stars", stars).update();
	}

	List<Long> findWatchlist(Long userId) {
		return db.sql("SELECT movie_id FROM film_notes WHERE user_id = ? AND on_watchlist ORDER BY movie_id")
			.param(userId)
			.query(Long.class)
			.list();
	}

	/** Returns 0 if there is no such film. */
	int watch(Long userId, Long movieId) {
		return db.sql("""
				INSERT INTO film_notes (user_id, movie_id, on_watchlist) SELECT ?, id, TRUE FROM movies WHERE id = ? AND event_id IS NULL
				ON CONFLICT (user_id, movie_id) DO UPDATE SET on_watchlist = TRUE
				""").params(userId, movieId).update();
	}

	void unwatch(Long userId, Long movieId) {
		db.sql("UPDATE film_notes SET on_watchlist = FALSE WHERE user_id = ? AND movie_id = ?").params(userId, movieId).update();
	}

	/** The secret part of the address their calendar app subscribes to, empty without one. */
	Optional<String> findCalendarToken(Long userId) {
		return db.sql("SELECT calendar_token FROM users WHERE id = ? AND calendar_token IS NOT NULL").param(userId).query(String.class).optional();
	}

	/** Another token, or none, ends the subscription to the old address at once. */
	void setCalendarToken(Long userId, String token) {
		db.sql("UPDATE users SET calendar_token = ? WHERE id = ?").params(Arrays.asList(token, userId)).update();
	}

	Optional<Subscriber> findSubscriber(String token) {
		return db.sql("SELECT id, language FROM users WHERE calendar_token = ?").param(token).query(Subscriber.class).optional();
	}

	void deleteByUser(Long userId) {
		setCalendarToken(userId, null);
		db.sql("DELETE FROM film_notes WHERE user_id = ?").param(userId).update();
	}

}
