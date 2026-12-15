package com.cinema.catalog;

import java.time.Instant;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** hallId is optional: an event may be outside the halls. */
record EventRequest(@NotBlank @Size(max = 200) String title,
		@NotBlank @Size(max = 5000) String description,
		@Pattern(regexp = "https://\\S+") @Size(max = 500) String imageUrl,
		Long hallId,
		@NotNull @Future Instant startsAt) {
}
