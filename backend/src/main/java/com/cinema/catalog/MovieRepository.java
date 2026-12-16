package com.cinema.catalog;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface MovieRepository extends JpaRepository<Movie, Long> {

	String SELECT_DTO = """
			select new com.cinema.catalog.MovieDto(m.id, m.title, m.description, m.genre, m.durationMinutes, m.posterUrl,
			    m.trailerUrl, m.releaseDate, m.tmdbId,
			    (select i.id from MovieImage i where i.movieId = m.id and i.kind = POSTER),
			    (select i.id from MovieImage i where i.movieId = m.id and i.kind = BACKDROP), m.eventId, m.moods)
			from Movie m
			""";

	@Query(SELECT_DTO + "where m.eventId is null order by m.title")
	List<MovieDto> findAllDtos();

	@Query(SELECT_DTO + "where m.id = :id")
	Optional<MovieDto> findDtoById(Long id);

	Optional<Movie> findByIdAndEventIdIsNull(Long id);

	Optional<Movie> findByEventId(Long eventId);

	List<Movie> findByArtworkCheckedAtIsNullAndEventIdIsNull();

	/** Returns 0 if the film was edited in the meantime, because the pictures would belong to the old title. */
	@Modifying
	@Query("""
			update Movie m set m.artworkCheckedAt = :now
			where m.id = :id and m.title = :title and m.tmdbId is not distinct from :tmdbId
			""")
	int markArtworkChecked(Long id, String title, Long tmdbId, Instant now);

}
