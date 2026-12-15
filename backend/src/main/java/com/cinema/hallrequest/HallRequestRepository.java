package com.cinema.hallrequest;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface HallRequestRepository extends JpaRepository<HallRequest, Long> {

	record HallRequestDto(Long id, String email, Long hallId, String hallName, Instant startsAt, Instant endsAt,
			int guestCount, String message, HallRequest.Status status) {
	}

	String SELECT_DTO = """
			select new com.cinema.hallrequest.HallRequestRepository$HallRequestDto(
			    r.id, u.email, h.id, h.name, r.startsAt, r.endsAt, r.guestCount, r.message, r.status)
			from HallRequest r join User u on u.id = r.userId join Hall h on h.id = r.hallId
			""";

	@Query(SELECT_DTO + "order by r.id desc")
	List<HallRequestDto> findAllDtos();

	@Query(SELECT_DTO + "where r.id = :id")
	HallRequestDto findDto(Long id);

	@Modifying
	@Query("delete from HallRequest r where r.userId = :userId and r.status <> APPROVED")
	void deleteUnapproved(Long userId);

	@Modifying
	@Query("update HallRequest r set r.message = null where r.userId = :userId")
	void clearMessages(Long userId);

	/** Only a pending request can be decided, so two admins can't overwrite each other. */
	@Modifying
	@Query("update HallRequest r set r.status = :status where r.id = :id and r.status = PENDING")
	int decide(Long id, HallRequest.Status status);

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
