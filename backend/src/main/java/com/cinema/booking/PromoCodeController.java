package com.cinema.booking;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.cinema.booking.DiscountService.PromoCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/admin/promo-codes")
class PromoCodeController {

	/** Either percent or amount. expiresOn is the last day it works. */
	record PromoCodeRequest(@NotNull @Pattern(regexp = "[A-Za-z0-9-]{3,20}") String code,
			@Min(1) @Max(100) Integer percent,
			@DecimalMin("0.01") @Digits(integer = 4, fraction = 2) BigDecimal amount,
			LocalDate expiresOn, @Min(1) Integer maxUses) {
	}

	private final DiscountService discounts;

	PromoCodeController(DiscountService discounts) {
		this.discounts = discounts;
	}

	@GetMapping
	List<PromoCode> list() {
		return discounts.findPromoCodes();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	PromoCode create(@Valid @RequestBody PromoCodeRequest request) {
		return save(null, request);
	}

	@PutMapping("/{id}")
	PromoCode update(@PathVariable Long id, @Valid @RequestBody PromoCodeRequest request) {
		return save(id, request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable Long id) {
		discounts.deletePromoCode(id);
	}

	private PromoCode save(Long id, PromoCodeRequest request) {
		if ((request.percent() == null) == (request.amount() == null)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give either a percentage or an amount");
		}
		return discounts.savePromoCode(id, request.code(), request.percent(), request.amount(), request.expiresOn(), request.maxUses());
	}

}
