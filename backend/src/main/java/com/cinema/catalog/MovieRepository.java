package com.cinema.catalog;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface MovieRepository extends JpaRepository<Movie, Long> {

	List<MovieDto> findAllByOrderByTitle();

	Optional<MovieDto> findDtoById(Long id);

}
