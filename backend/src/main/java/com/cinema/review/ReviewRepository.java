package com.cinema.review;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ReviewRepository extends JpaRepository<Review, Long> {

	record ReviewRow(Long id, String movieTitle, String email, String name, int stars, String text, boolean hidden,
			Instant createdAt) {
	}

	/** average is null without reviews. */
	record Score(Double average, long count) {
	}

	String SELECT_ROW = """
			select new com.cinema.review.ReviewRepository$ReviewRow(r.id, m.title, u.email, u.name, r.stars, r.text, r.hidden, r.createdAt)
			from Review r join User u on u.id = r.userId join Movie m on m.id = r.movieId
			""";

	@Query(SELECT_ROW + "where r.movieId = :movieId and r.hidden = false order by r.id desc")
	List<ReviewRow> findVisible(Long movieId, Limit limit);

	@Query("""
			select new com.cinema.review.ReviewRepository$Score(avg(r.stars), count(r))
			from Review r where r.movieId = :movieId and r.hidden = false
			""")
	Score findScore(Long movieId);

	@Query(SELECT_ROW + "where r.movieId = :movieId and r.userId = :userId")
	Optional<ReviewRow> findOwn(Long movieId, Long userId);

	@Query(SELECT_ROW + "order by r.id desc")
	List<ReviewRow> findAllRows();

	/** Whether they paid for a showing of this film that has ended. */
	@Query(value = """
			SELECT EXISTS (
			    SELECT 1 FROM bookings b
			    JOIN showtimes st ON st.id = b.showtime_id
			    JOIN movies m ON m.id = st.movie_id
			    WHERE b.user_id = :userId AND b.status = 'PAID' AND m.id = :movieId
			      AND st.starts_at + m.duration_minutes * INTERVAL '1 minute' <= :now)
			""", nativeQuery = true)
	boolean hasSeen(Long userId, Long movieId, Instant now);

	@Modifying
	@Query("delete from Review r where r.userId = :userId")
	void deleteByUser(Long userId);

}
