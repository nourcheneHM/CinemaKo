package com.cinema.booking;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.cinema.auth.User.Language;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface WaitlistRepository extends JpaRepository<WaitlistEntry, Long> {

	/** position is null once they were told about a free seat. */
	record Place(Long showtimeId, Long position, Instant notifiedAt) {
	}

	record Offer(String email, Long movieId, Long showtimeId, String movieTitle, String hallName, Instant startsAt, boolean isEvent,
			Language language) {
	}

	/** Seats of showtime st that nobody holds or has paid for. */
	String FREE_SEATS = """
			((SELECT count(*) FROM seats WHERE hall_id = st.hall_id)
			 - (SELECT count(*) FROM booking_seats bs JOIN bookings b ON b.id = bs.booking_id
			    WHERE bs.showtime_id = st.id AND (b.status <> 'HELD' OR b.hold_expires_at > :now)))
			""";

	@Query(value = "SELECT " + FREE_SEATS + " FROM showtimes st WHERE st.id = :showtimeId", nativeQuery = true)
	long countFreeSeats(Long showtimeId, Instant now);

	Optional<WaitlistEntry> findByShowtimeIdAndUserId(Long showtimeId, Long userId);

	@Query("""
			select new com.cinema.booking.WaitlistRepository$Place(w.showtimeId,
			    case when w.notifiedAt is null then (select count(o) from WaitlistEntry o
			        where o.showtimeId = w.showtimeId and o.notifiedAt is null and o.id <= w.id) end, w.notifiedAt)
			from WaitlistEntry w join Showtime st on st.id = w.showtimeId
			where w.userId = :userId and st.startsAt > :now
			""")
	List<Place> findPlaces(Long userId, Instant now);

	/** One run at a time: two would count the same free seats. */
	@Query(value = "SELECT 1 FROM pg_advisory_xact_lock(hashtext('waitlist'))", nativeQuery = true)
	int lock();

	/**
	 * Marks the next people as told and returns their ids in queue order: one person for each free seat, not counting
	 * seats that someone told after askedSince may still be booking.
	 */
	@Query(value = """
			WITH next AS (
			    SELECT w.id FROM (
			        SELECT id, showtime_id, row_number() OVER (PARTITION BY showtime_id ORDER BY id) AS place
			        FROM waitlist WHERE notified_at IS NULL
			    ) w JOIN showtimes st ON st.id = w.showtime_id
			    WHERE st.starts_at > :now AND w.place <= """ + FREE_SEATS + """
			        - (SELECT count(*) FROM waitlist asked
			           WHERE asked.showtime_id = st.id AND asked.notified_at > :askedSince
			             AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.showtime_id = st.id
			                 AND b.user_id = asked.user_id AND b.status IN ('HELD', 'PAID')))
			), told AS (
			    UPDATE waitlist SET notified_at = :now WHERE id IN (SELECT id FROM next) RETURNING id
			)
			SELECT id FROM told ORDER BY id
			""", nativeQuery = true)
	List<Long> tellNext(Instant now, Instant askedSince);

	@Query("""
			select new com.cinema.booking.WaitlistRepository$Offer(u.email, m.id, st.id, m.title, h.name, st.startsAt, m.eventId is not null, u.language)
			from WaitlistEntry w join User u on u.id = w.userId join Showtime st on st.id = w.showtimeId
			join Movie m on m.id = st.movieId join Hall h on h.id = st.hallId
			where w.id = :id
			""")
	Offer findOffer(Long id);

	@Modifying
	@Query("delete from WaitlistEntry w where w.showtimeId = :showtimeId and w.userId = :userId")
	void leave(Long showtimeId, Long userId);

	@Modifying
	@Query("delete from WaitlistEntry w where w.userId = :userId")
	void deleteByUser(Long userId);

}
