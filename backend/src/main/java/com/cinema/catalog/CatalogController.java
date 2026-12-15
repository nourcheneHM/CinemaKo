package com.cinema.catalog;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class CatalogController {

	private final MovieRepository movies;
	private final ShowtimeRepository showtimes;
	private final EventRepository events;
	private final HallRepository halls;

	CatalogController(MovieRepository movies, ShowtimeRepository showtimes, EventRepository events,
			HallRepository halls) {
		this.movies = movies;
		this.showtimes = showtimes;
		this.events = events;
		this.halls = halls;
	}

	@GetMapping("/movies")
	List<MovieDto> movies() {
		return movies.findAllByOrderByTitle();
	}

	@GetMapping("/movies/{id}")
	MovieDto movie(@PathVariable Long id) {
		return movies.findDtoById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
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

	@GetMapping("/events")
	List<EventDto> upcomingEvents() {
		return events.findAfter(Instant.now());
	}

}
