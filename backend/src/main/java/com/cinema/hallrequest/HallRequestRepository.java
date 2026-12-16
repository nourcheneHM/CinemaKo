package com.cinema.hallrequest;

import java.time.Instant;
import java.util.List;

import com.cinema.auth.User.Language;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface HallRequestRepository extends JpaRepository<HallRequest, Long> {

	/** name is the customer's, if they gave one. */
	record HallRequestDto(Long id, String name, String email, Long hallId, String hallName, Instant startsAt, Instant endsAt,
			int guestCount, String message, HallRequest.Status status, String adminNote, Language language) {
	}

	/** A film or an event that has a showtime. soldSeats counts paid bookings only. */
	record Showing(Long showtimeId, boolean isEvent, Long hallId, String hallName, String title, Instant startsAt,
			int durationMinutes, Long soldSeats, Long capacity) {
	}

	String SELECT_DTO = """
			select new com.cinema.hallrequest.HallRequestRepository$HallRequestDto(
			    r.id, u.name, u.email, h.id, h.name, r.startsAt, r.endsAt, r.guestCount, r.message, r.status, r.adminNote, u.language)
			from HallRequest r join User u on u.id = r.userId join Hall h on h.id = r.hallId
			""";

	@Query(SELECT_DTO + "order by r.id desc")
	List<HallRequestDto> findAllDtos();

	@Query(SELECT_DTO + "where r.userId = :userId order by r.startsAt desc")
	List<HallRequestDto> findDtosByUser(Long userId);

	/** Approved private hires that take place, even partly, between the two times. */
	@Query(SELECT_DTO + "where r.status = APPROVED and r.startsAt < :to and r.endsAt > :from order by r.startsAt")
	List<HallRequestDto> findApproved(Instant from, Instant to);

	@Query("""
			select new com.cinema.hallrequest.HallRequestRepository$Showing(st.id, m.eventId is not null, h.id, h.name, m.title,
			    st.startsAt, m.durationMinutes,
			    (select count(bs) from Booking b join b.seats bs where b.showtimeId = st.id and b.status = PAID),
			    (select count(s) from Seat s where s.hallId = h.id))
			from Showtime st join Movie m on m.id = st.movieId join Hall h on h.id = st.hallId
			where st.startsAt >= :from and st.startsAt < :to
			""")
	List<Showing> findShowings(Instant from, Instant to);

	boolean existsByIdAndUserId(Long id, Long userId);

	@Query(SELECT_DTO + "where r.id = :id")
	HallRequestDto findDto(Long id);

	@Modifying
	@Query("delete from HallRequest r where r.userId = :userId and r.status <> APPROVED")
	void deleteUnapproved(Long userId);

	@Modifying
	@Query("update HallRequest r set r.message = null, r.adminNote = null where r.userId = :userId")
	void clearMessages(Long userId);

	/** Only a pending request can be decided, so two admins can't overwrite each other. */
	@Modifying
	@Query("update HallRequest r set r.status = :status, r.adminNote = :note where r.id = :id and r.status = PENDING")
	int decide(Long id, HallRequest.Status status, String note);

	/** The customer's own: any pending one, and an approved one until it starts. */
	@Modifying
	@Query("""
			update HallRequest r set r.status = CANCELLED
			where r.id = :id and r.userId = :userId and (r.status = PENDING or r.status = APPROVED and r.startsAt > :now)
			""")
	int cancelOwn(Long id, Long userId, Instant now);

	@Modifying
	@Query("""
			update HallRequest r set r.status = CANCELLED, r.adminNote = :note
			where r.id = :id and r.status = APPROVED and r.startsAt > :now
			""")
	int cancelApproved(Long id, String note, Instant now);

	/** Whether this request overlaps a showtime or another approved request in the same hall. */
	@Query(value = """
			SELECT EXISTS (
			    SELECT 1
			    FROM hall_requests r
			    JOIN showtimes s ON s.hall_id = r.hall_id
			    JOIN movies m ON m.id = s.movie_id
			    WHERE r.id = :id
			      AND s.starts_at < r.ends_at
			      AND r.starts_at < s.starts_at + m.duration_minutes * INTERVAL '1 minute')
			OR EXISTS (
			    SELECT 1
			    FROM hall_requests r
			    JOIN hall_requests o ON o.hall_id = r.hall_id AND o.id <> r.id AND o.status = 'APPROVED'
			    WHERE r.id = :id AND o.starts_at < r.ends_at AND r.starts_at < o.ends_at)
			""", nativeQuery = true)
	boolean hasOverlap(Long id);

}
