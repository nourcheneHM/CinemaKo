package com.cinema.catalog;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

record ShowtimeRequest(@NotNull Long movieId, @NotNull Long hallId, @NotNull @Future Instant startsAt,
		@NotNull @Positive @Digits(integer = 6, fraction = 2) BigDecimal basePrice) {
}
