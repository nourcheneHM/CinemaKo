package com.cinema.catalog;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SnackRepository extends JpaRepository<Snack, Long> {

	List<Snack> findAllByOrderByKindDescName();

	List<Snack> findByAvailableTrueOrderByKindDescName();

}
