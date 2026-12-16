package com.cinema.catalog;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** hallId is optional: an event may be outside the halls. In a hall, its seats are sold, so it needs a length and a price. */
record EventRequest(@NotBlank @Size(max = 200) String title,
		@NotBlank @Size(max = 5000) String description,
		@Pattern(regexp = "https://\\S+") @Size(max = 500) String imageUrl,
		Long hallId,
		@NotNull @Future Instant startsAt,
		@Min(1) @Max(600) Integer durationMinutes,
		@Positive @Digits(integer = 6, fraction = 2) BigDecimal basePrice) {
}
