package com.cinema.booking;

import java.math.BigDecimal;
import java.util.List;

import com.cinema.auth.AuthRateLimiter;
import com.cinema.booking.BookingController.CheckoutDto;
import com.cinema.booking.GiftCardService.Bought;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class GiftCardController {

	record GiftCardRequest(@NotNull BigDecimal amount, @NotBlank @Email @Size(max = 254) String recipientEmail,
			@Size(max = 300) String message) {
	}

	private final GiftCardService giftCards;
	private final AuthRateLimiter rateLimiter;

	GiftCardController(GiftCardService giftCards, AuthRateLimiter rateLimiter) {
		this.giftCards = giftCards;
		this.rateLimiter = rateLimiter;
	}

	/** The amounts on sale. */
	@GetMapping("/gift-cards")
	List<BigDecimal> amounts() {
		return GiftCardService.AMOUNTS;
	}

	@PostMapping("/gift-cards")
	CheckoutDto buy(@Valid @RequestBody GiftCardRequest request, @AuthenticationPrincipal Jwt jwt) {
		rateLimiter.check("gift-card", jwt.getSubject()); // each one calls Stripe
		String message = request.message() == null || request.message().isBlank() ? null : request.message().strip();
		return new CheckoutDto(giftCards.buy(Long.valueOf(jwt.getSubject()), request.amount(), request.recipientEmail(), message));
	}

	@GetMapping("/me/gift-cards")
	List<Bought> bought(@AuthenticationPrincipal Jwt jwt) {
		return giftCards.findBought(Long.valueOf(jwt.getSubject()));
	}

}
