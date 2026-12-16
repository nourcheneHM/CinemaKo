package com.cinema.review;

import java.time.Instant;
import java.util.List;

import com.cinema.auth.AccountDeleted;
import com.cinema.review.ReviewRepository.ReviewRow;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class ReviewController {

	// shortcut: a film page shows the newest 50; add paging when films get more
	private static final Limit NEWEST = Limit.of(50);

	record ReviewRequest(@NotNull @Min(1) @Max(5) Integer stars, @NotBlank @Size(max = 2000) String text) {
	}

	record HiddenRequest(@NotNull Boolean hidden) {
	}

	/** author is a first name, or null. */
	record ReviewDto(Long id, String author, int stars, String text, boolean hidden, Instant createdAt) {

		static ReviewDto of(ReviewRow row) {
			String author = row.name() == null ? null : row.name().strip().split(" ")[0];
			return new ReviewDto(row.id(), author, row.stars(), row.text(), row.hidden(), row.createdAt());
		}

	}

	record MovieReviewsDto(Double average, long count, List<ReviewDto> reviews) {
	}

	/** review is null until they write one. */
	record MyReviewDto(boolean allowed, ReviewDto review) {
	}

	private final ReviewRepository reviews;

	ReviewController(ReviewRepository reviews) {
		this.reviews = reviews;
	}

	@GetMapping("/movies/{movieId}/reviews")
	MovieReviewsDto movieReviews(@PathVariable Long movieId) {
		var score = reviews.findScore(movieId);
		return new MovieReviewsDto(score.average(), score.count(),
				reviews.findVisible(movieId, NEWEST).stream().map(ReviewDto::of).toList());
	}

	@GetMapping("/me/movies/{movieId}/review")
	MyReviewDto myReview(@PathVariable Long movieId, @AuthenticationPrincipal Jwt jwt) {
		Long userId = Long.valueOf(jwt.getSubject());
		return new MyReviewDto(reviews.hasSeen(userId, movieId, Instant.now()),
				reviews.findOwn(movieId, userId).map(ReviewDto::of).orElse(null));
	}

	@PostMapping("/movies/{movieId}/reviews")
	@ResponseStatus(HttpStatus.CREATED)
	void write(@PathVariable Long movieId, @Valid @RequestBody ReviewRequest request, @AuthenticationPrincipal Jwt jwt) {
		Long userId = Long.valueOf(jwt.getSubject());
		if (!reviews.hasSeen(userId, movieId, Instant.now())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can review a film after you have seen it with a paid ticket");
		}
		try {
			// The unique constraint on (movie_id, user_id) keeps it to one
			reviews.saveAndFlush(new Review(movieId, userId, request.stars(), request.text().strip()));
		}
		catch (DataIntegrityViolationException e) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "You already reviewed this film");
		}
	}

	@GetMapping("/admin/reviews")
	List<ReviewRow> allReviews() {
		return reviews.findAllRows();
	}

	@PutMapping("/admin/reviews/{id}/hidden")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Transactional
	void hide(@PathVariable Long id, @Valid @RequestBody HiddenRequest request) {
		reviews.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)).setHidden(request.hidden());
	}

	@EventListener
	@Transactional
	void accountDeleted(AccountDeleted event) {
		reviews.deleteByUser(event.userId());
	}

}
