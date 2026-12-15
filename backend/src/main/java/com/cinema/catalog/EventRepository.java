package com.cinema.catalog;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface EventRepository extends JpaRepository<Event, Long> {

	String SELECT_DTO = """
			select new com.cinema.catalog.EventDto(e.id, e.title, e.description, e.imageUrl, h.id, h.name, e.startsAt)
			from Event e left join Hall h on h.id = e.hallId
			""";

	@Query(SELECT_DTO + "where e.startsAt > :after order by e.startsAt")
	List<EventDto> findAfter(Instant after);

	@Query(SELECT_DTO + "where e.id = :id")
	Optional<EventDto> findDtoById(Long id);

}
