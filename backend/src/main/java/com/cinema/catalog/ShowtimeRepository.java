package com.cinema.catalog;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {

	String SELECT_DTO = """
			select new com.cinema.catalog.ShowtimeDto(s.id, m.id, m.title, h.id, h.name, s.startsAt, s.basePrice)
			from Showtime s join Movie m on m.id = s.movieId join Hall h on h.id = s.hallId
			""";

	/** Films only: events are listed and edited on their own. */
	@Query(SELECT_DTO + "where m.eventId is null order by s.startsAt, h.name")
	List<ShowtimeDto> findAllDtos();

	@Query(SELECT_DTO + "where m.eventId is null and s.startsAt > :after order by s.startsAt, h.name")
	List<ShowtimeDto> findUpcoming(Instant after);

	@Query(SELECT_DTO + "where m.id = :movieId and s.startsAt > :after order by s.startsAt, h.name")
	List<ShowtimeDto> findUpcoming(Long movieId, Instant after);

	@Query(SELECT_DTO + "where s.id = :id")
	Optional<ShowtimeDto> findDtoById(Long id);

	Optional<Showtime> findByMovieId(Long movieId);

	/** Blocks admin edits of this showtime until the caller's transaction ends; other readers are not blocked. */
	@Lock(LockModeType.PESSIMISTIC_READ)
	@Query("select s from Showtime s where s.id = :id")
	Optional<Showtime> findLockedById(Long id);

	/** One schedule change at a time, so two admins can't both pass an overlap check. Doesn't block reads or bookings. */
	@Modifying
	@Query(value = "LOCK TABLE showtimes IN SHARE ROW EXCLUSIVE MODE", nativeQuery = true)
	void lockSchedule();

	/** Whether any showtime of this movie overlaps another showtime or an approved hall request in the same hall. */
	@Query(value = """
			SELECT EXISTS (
			    SELECT 1
			    FROM showtimes a
			    JOIN movies ma ON ma.id = a.movie_id
			    JOIN showtimes b ON b.hall_id = a.hall_id AND b.id <> a.id
			    JOIN movies mb ON mb.id = b.movie_id
			    WHERE a.movie_id = :movieId
			      AND a.starts_at < b.starts_at + mb.duration_minutes * INTERVAL '1 minute'
			      AND b.starts_at < a.starts_at + ma.duration_minutes * INTERVAL '1 minute')
			OR EXISTS (
			    SELECT 1
			    FROM showtimes s
			    JOIN movies m ON m.id = s.movie_id
			    JOIN hall_requests r ON r.hall_id = s.hall_id AND r.status = 'APPROVED'
			    WHERE s.movie_id = :movieId
			      AND s.starts_at < r.ends_at
			      AND r.starts_at < s.starts_at + m.duration_minutes * INTERVAL '1 minute')
			""", nativeQuery = true)
	boolean hasOverlap(Long movieId);

	@Query(value = "SELECT EXISTS (SELECT 1 FROM booking_seats WHERE showtime_id = :id)", nativeQuery = true)
	boolean hasTakenSeats(Long id);

}
