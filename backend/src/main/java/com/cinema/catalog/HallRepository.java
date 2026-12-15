package com.cinema.catalog;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface HallRepository extends JpaRepository<Hall, Long> {

	@Query("""
			select new com.cinema.catalog.HallDto(h.id, h.name, count(s))
			from Hall h left join Seat s on s.hallId = h.id
			group by h.id, h.name order by h.name
			""")
	List<HallDto> findAllDtos();

}
