package com.cinema.catalog;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.cinema.catalog.MovieImage.Kind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Downloads each film's poster and backdrop from TMDB once and keeps them in the database. */
@Component
class TmdbArtwork {

	private record Film(String poster_path, String backdrop_path) {
	}

	private record Results(List<Film> results) {
	}

	private static final Logger log = LoggerFactory.getLogger(TmdbArtwork.class);

	private final MovieRepository movies;
	private final MovieImageRepository images;
	private final TransactionTemplate transaction;
	private final String key;
	private final String apiUrl;
	private final String imageUrl;
	private final RestClient http;

	TmdbArtwork(MovieRepository movies, MovieImageRepository images, TransactionTemplate transaction,
			@Value("${app.tmdb-key}") String key, @Value("${app.tmdb-api-url}") String apiUrl,
			@Value("${app.tmdb-image-url}") String imageUrl) {
		this.movies = movies;
		this.images = images;
		this.transaction = transaction;
		this.key = key;
		this.apiUrl = apiUrl;
		this.imageUrl = imageUrl;
		var requests = new JdkClientHttpRequestFactory();
		requests.setReadTimeout(Duration.ofSeconds(20));
		this.http = RestClient.builder().requestFactory(requests).build();
	}

	/** New films, and films whose title or TMDB number changed. */
	@Scheduled(fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
	void fetchMissing() {
		if (key.isBlank()) {
			return;
		}
		for (Movie movie : movies.findByArtworkCheckedAtIsNullAndEventIdIsNull()) {
			try {
				fetch(movie);
			}
			catch (RestClientException e) {
				// Tried again in a minute. Only the type is logged, because a message can contain the key.
				log.warn("TMDB could not be read for film {}: {}", movie.getId(), e.getClass().getSimpleName());
			}
		}
	}

	void fetch(Movie movie) {
		Film film = find(movie);
		byte[] poster = film == null ? null : download("/w500", film.poster_path());
		byte[] backdrop = film == null ? null : download("/w1280", film.backdrop_path());
		transaction.executeWithoutResult(status -> {
			if (movies.markArtworkChecked(movie.getId(), movie.getTitle(), movie.getTmdbId(), Instant.now()) == 0) {
				return; // edited or deleted during the download
			}
			images.deleteByMovieId(movie.getId());
			if (poster != null) {
				images.save(new MovieImage(movie.getId(), Kind.POSTER, poster));
			}
			if (backdrop != null) {
				images.save(new MovieImage(movie.getId(), Kind.BACKDROP, backdrop));
			}
		});
	}

	private Film find(Movie movie) {
		if (movie.getTmdbId() == null) {
			var found = get("/search/movie?query={title}&api_key={key}", Results.class, movie.getTitle(), key);
			return found.results().isEmpty() ? null : found.results().getFirst();
		}
		try {
			return get("/movie/{id}?api_key={key}", Film.class, movie.getTmdbId(), key);
		}
		catch (HttpClientErrorException.NotFound e) {
			return null;
		}
	}

	private <T> T get(String path, Class<T> type, Object... variables) {
		return http.get().uri(apiUrl + path, variables).retrieve().body(type);
	}

	private byte[] download(String size, String path) {
		return path == null ? null : http.get().uri(imageUrl + size + path).retrieve().body(byte[].class);
	}

}
