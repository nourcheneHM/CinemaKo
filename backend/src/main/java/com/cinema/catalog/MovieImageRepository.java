package com.cinema.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface MovieImageRepository extends JpaRepository<MovieImage, Long> {

	@Modifying
	@Query("delete from MovieImage i where i.movieId = :movieId")
	void deleteByMovieId(Long movieId);

}
