package com.cinema.catalog;

import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A small web server plays TMDB. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TmdbArtworkTests {

	@Autowired MockMvc mvc;
	@Autowired MovieRepository movies;
	@Autowired MovieImageRepository images;
	@Autowired TransactionTemplate transaction;

	private final List<String> requests = new ArrayList<>();
	private HttpServer tmdb;
	private String json;
	private int apiStatus = 200;
	private TmdbArtwork artwork;

	@BeforeEach
	void startTmdb() throws Exception {
		tmdb = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		tmdb.createContext("/", exchange -> {
			String uri = URLDecoder.decode(exchange.getRequestURI().toString(), StandardCharsets.UTF_8);
			requests.add(uri);
			boolean api = uri.startsWith("/api");
			byte[] body = (api ? json : "picture " + uri).getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", api ? "application/json" : "image/jpeg");
			exchange.sendResponseHeaders(api ? apiStatus : 200, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		tmdb.start();
		String url = "http://localhost:" + tmdb.getAddress().getPort();
		artwork = new TmdbArtwork(movies, images, transaction, "k3y", url + "/api", url + "/img");
	}

	@AfterEach
	void stopTmdb() {
		tmdb.stop(0);
	}

	@Test
	void picturesAreFetchedOnceAndServedByUs() throws Exception {
		json = "{\"results\":[{\"poster_path\":\"/p.jpg\",\"backdrop_path\":\"/b.jpg\"},{\"poster_path\":\"/wrong.jpg\"}]}";
		Movie movie = save("Tom & Jerry?", null);
		artwork.fetch(movie);

		assertThat(requests).containsExactly("/api/search/movie?query=Tom & Jerry?&api_key=k3y", "/img/w500/p.jpg", "/img/w1280/b.jpg");
		MovieDto dto = movies.findDtoById(movie.getId()).orElseThrow();
		mvc.perform(get("/api/movies/images/" + dto.posterImageId())).andExpect(status().isOk())
			.andExpect(content().contentType("image/jpeg")).andExpect(content().string("picture /img/w500/p.jpg"))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("immutable")));
		mvc.perform(get("/api/movies/images/" + dto.backdropImageId())).andExpect(content().string("picture /img/w1280/b.jpg"));
		assertThat(needsArtwork(movie)).isFalse();
	}

	@Test
	void changingTheTmdbNumberReplacesThePictures() {
		json = "{\"results\":[{\"poster_path\":\"/p.jpg\",\"backdrop_path\":\"/b.jpg\"}]}";
		Movie movie = save("hold", null);
		artwork.fetch(movie);
		Long before = movies.findDtoById(movie.getId()).orElseThrow().posterImageId();

		movie = movies.findById(movie.getId()).orElseThrow();
		movie.update(request("hold", 42L));
		movies.saveAndFlush(movie);
		assertThat(needsArtwork(movie)).isTrue();
		json = "{\"poster_path\":\"/other.jpg\",\"backdrop_path\":null}";
		artwork.fetch(movie);

		assertThat(requests).contains("/api/movie/42?api_key=k3y", "/img/w500/other.jpg");
		MovieDto dto = movies.findDtoById(movie.getId()).orElseThrow();
		assertThat(dto.posterImageId()).isNotNull().isNotEqualTo(before);
		assertThat(dto.backdropImageId()).isNull();
	}

	@Test
	void unknownFilmsAreNotAskedAgainButFailuresAre() {
		json = "{\"results\":[]}";
		Movie unknown = save("nobody made this", null);
		artwork.fetch(unknown);
		assertThat(needsArtwork(unknown)).isFalse();

		apiStatus = 401;
		Movie failed = save("wrong key", null);
		assertThatThrownBy(() -> artwork.fetch(failed)).isInstanceOf(RestClientException.class);
		assertThat(needsArtwork(failed)).isTrue();
	}

	private boolean needsArtwork(Movie movie) {
		return movies.findByArtworkCheckedAtIsNullAndEventIdIsNull().stream().anyMatch(other -> other.getId().equals(movie.getId()));
	}

	private Movie save(String title, Long tmdbId) {
		var movie = new Movie();
		movie.update(request(title, tmdbId));
		return movies.saveAndFlush(movie);
	}

	private static MovieRequest request(String title, Long tmdbId) {
		return new MovieRequest(title, "x", "x", 90, null, null, null, tmdbId, null);
	}

}
