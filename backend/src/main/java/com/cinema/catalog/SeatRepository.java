package com.cinema.catalog;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SeatRepository extends JpaRepository<Seat, Long> {

	List<Seat> findByHallIdOrderByRowLabelAscNumberAsc(Long hallId);

	List<Seat> findByHallIdAndIdInOrderById(Long hallId, Collection<Long> ids);

}
