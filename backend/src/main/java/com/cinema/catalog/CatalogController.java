package com.cinema.catalog;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class CatalogController {

	private final MovieRepository movies;
	private final MovieImageRepository images;
	private final ShowtimeRepository showtimes;
	private final EventRepository events;
	private final HallRepository halls;
	private final SnackRepository snacks;

	CatalogController(MovieRepository movies, MovieImageRepository images, ShowtimeRepository showtimes,
			EventRepository events, HallRepository halls, SnackRepository snacks) {
		this.movies = movies;
		this.images = images;
		this.showtimes = showtimes;
		this.events = events;
		this.halls = halls;
		this.snacks = snacks;
	}

	@GetMapping("/movies")
	List<MovieDto> movies() {
		return movies.findAllDtos();
	}

	@GetMapping("/movies/{id}")
	MovieDto movie(@PathVariable Long id) {
		return movies.findDtoById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	@GetMapping(path = "/movies/images/{id}", produces = MediaType.IMAGE_JPEG_VALUE)
	ResponseEntity<byte[]> image(@PathVariable Long id) {
		var image = images.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		return ResponseEntity.ok()
			.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
			.body(image.getBytes());
	}

	@GetMapping("/showtimes")
	List<ShowtimeDto> allUpcomingShowtimes() {
		return showtimes.findUpcoming(Instant.now());
	}

	@GetMapping("/movies/{id}/showtimes")
	List<ShowtimeDto> upcomingShowtimes(@PathVariable Long id) {
		movie(id); // 404 for an unknown movie
		return showtimes.findUpcoming(id, Instant.now());
	}

	@GetMapping("/halls")
	List<HallDto> halls() {
		return halls.findAllDtos();
	}

	/** What can be ordered now: snacks first, then combos. */
	@GetMapping("/snacks")
	List<SnackDto> snacks() {
		return snacks.findByAvailableTrueOrderByKindDescName().stream().map(Snack::toDto).toList();
	}

	@GetMapping("/events")
	List<EventDto> upcomingEvents() {
		return events.findAfter(Instant.now());
	}

}
