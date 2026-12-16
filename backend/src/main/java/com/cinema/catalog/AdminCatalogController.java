package com.cinema.catalog;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Access is restricted to ADMIN in SecurityConfig. */
@RestController
@RequestMapping("/api/admin")
@Transactional
class AdminCatalogController {

	private final MovieRepository movies;
	private final ShowtimeRepository showtimes;
	private final EventRepository events;
	private final HallRepository halls;
	private final SnackRepository snacks;

	AdminCatalogController(MovieRepository movies, ShowtimeRepository showtimes, EventRepository events,
			HallRepository halls, SnackRepository snacks) {
		this.movies = movies;
		this.showtimes = showtimes;
		this.events = events;
		this.halls = halls;
		this.snacks = snacks;
	}

	@GetMapping("/movies")
	List<MovieDto> listMovies() {
		return movies.findAllDtos();
	}

	@PostMapping("/movies")
	@ResponseStatus(HttpStatus.CREATED)
	MovieDto createMovie(@Valid @RequestBody MovieRequest request) {
		return saveMovie(new Movie(), request);
	}

	@PutMapping("/movies/{id}")
	MovieDto updateMovie(@PathVariable Long id, @Valid @RequestBody MovieRequest request) {
		showtimes.lockSchedule();
		MovieDto saved = saveMovie(findFilm(id), request);
		rejectOverlap(id); // a longer film can run into the next showtime
		return saved;
	}

	@DeleteMapping("/movies/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteMovie(@PathVariable Long id) {
		findFilm(id);
		delete(movies, id);
	}

	@GetMapping("/showtimes")
	List<ShowtimeDto> listShowtimes() {
		return showtimes.findAllDtos();
	}

	@PostMapping("/showtimes")
	@ResponseStatus(HttpStatus.CREATED)
	ShowtimeDto createShowtime(@Valid @RequestBody ShowtimeRequest request) {
		showtimes.lockSchedule();
		requireFilm(request.movieId());
		return saveShowtime(new Showtime(), request);
	}

	@PutMapping("/showtimes/{id}")
	ShowtimeDto updateShowtime(@PathVariable Long id, @Valid @RequestBody ShowtimeRequest request) {
		showtimes.lockSchedule();
		requireFilm(request.movieId());
		return updateShowtime(findFilmShowtime(id), request);
	}

	private ShowtimeDto updateShowtime(Showtime showtime, ShowtimeRequest request) {
		boolean hallChanged = !showtime.getHallId().equals(request.hallId());
		ShowtimeDto saved = saveShowtime(showtime, request);
		// Checked after the update has locked the row, so no hold can slip in between
		if (hallChanged && showtimes.hasTakenSeats(showtime.getId())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Seats are already taken, the hall can't change");
		}
		return saved;
	}

	@DeleteMapping("/showtimes/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteShowtime(@PathVariable Long id) {
		findFilmShowtime(id);
		delete(showtimes, id);
	}

	@GetMapping("/events")
	List<EventDto> listEvents() {
		return events.findAfter(Instant.EPOCH);
	}

	@PostMapping("/events")
	@ResponseStatus(HttpStatus.CREATED)
	EventDto createEvent(@Valid @RequestBody EventRequest request) {
		showtimes.lockSchedule();
		return saveEvent(new Event(), request);
	}

	@PutMapping("/events/{id}")
	EventDto updateEvent(@PathVariable Long id, @Valid @RequestBody EventRequest request) {
		showtimes.lockSchedule();
		return saveEvent(find(events, id), request);
	}

	@DeleteMapping("/events/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteEvent(@PathVariable Long id) {
		stopSelling(id);
		delete(events, id);
	}

	@GetMapping("/snacks")
	List<SnackDto> listSnacks() {
		return snacks.findAllByOrderByKindDescName().stream().map(Snack::toDto).toList();
	}

	@PostMapping("/snacks")
	@ResponseStatus(HttpStatus.CREATED)
	SnackDto createSnack(@Valid @RequestBody SnackRequest request) {
		return saveSnack(new Snack(), request);
	}

	@PutMapping("/snacks/{id}")
	SnackDto updateSnack(@PathVariable Long id, @Valid @RequestBody SnackRequest request) {
		return saveSnack(find(snacks, id), request);
	}

	/** Orders keep the name and price they were made with. */
	@DeleteMapping("/snacks/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteSnack(@PathVariable Long id) {
		delete(snacks, id);
	}

	private SnackDto saveSnack(Snack snack, SnackRequest request) {
		snack.update(request);
		return snacks.saveAndFlush(snack).toDto();
	}

	private MovieDto saveMovie(Movie movie, MovieRequest request) {
		movie.update(request);
		return movies.findDtoById(movies.saveAndFlush(movie).getId()).orElseThrow();
	}

	private ShowtimeDto saveShowtime(Showtime showtime, ShowtimeRequest request) {
		if (!movies.existsById(request.movieId()) || !halls.existsById(request.hallId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown movie or hall");
		}
		showtime.update(request);
		Long id = showtimes.saveAndFlush(showtime).getId();
		rejectOverlap(request.movieId());
		return showtimes.findDtoById(id).orElseThrow();
	}

	private EventDto saveEvent(Event event, EventRequest request) {
		if (request.hallId() != null && !halls.existsById(request.hallId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown hall");
		}
		if (request.hallId() != null && (request.durationMinutes() == null || request.basePrice() == null)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An event in a hall needs a length and a seat price");
		}
		event.update(request);
		Long id = events.saveAndFlush(event).getId();
		if (request.hallId() == null) {
			stopSelling(id);
		}
		else {
			Movie film = movies.findByEventId(id).orElseGet(Movie::new);
			film.update(id, request);
			Long filmId = movies.saveAndFlush(film).getId();
			var times = new ShowtimeRequest(filmId, request.hallId(), request.startsAt(), request.basePrice());
			showtimes.findByMovieId(filmId).ifPresentOrElse(showtime -> updateShowtime(showtime, times),
					() -> saveShowtime(new Showtime(), times));
		}
		return events.findDtoById(id).orElseThrow();
	}

	/** Fails with 409 once the event has bookings, like deleting a showtime. */
	private void stopSelling(Long eventId) {
		movies.findByEventId(eventId).ifPresent(film -> {
			showtimes.findByMovieId(film.getId()).ifPresent(showtime -> delete(showtimes, showtime.getId()));
			delete(movies, film.getId());
		});
	}

	/** The hidden film of an event only changes together with its event. */
	private Movie findFilm(Long id) {
		return movies.findByIdAndEventIdIsNull(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private Showtime findFilmShowtime(Long id) {
		Showtime showtime = find(showtimes, id);
		findFilm(showtime.getMovieId());
		return showtime;
	}

	private void requireFilm(Long id) {
		if (movies.findByIdAndEventIdIsNull(id).isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown movie or hall");
		}
	}

	private void rejectOverlap(Long movieId) {
		if (showtimes.hasOverlap(movieId)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"This overlaps another showtime, an event or a private booking in the same hall");
		}
	}

	private static <T> T find(JpaRepository<T, Long> repository, Long id) {
		return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private static <T> void delete(JpaRepository<T, Long> repository, Long id) {
		repository.delete(find(repository, id));
		repository.flush();
	}

}
