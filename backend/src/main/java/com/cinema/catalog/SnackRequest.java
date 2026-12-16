package com.cinema.catalog;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** imageUrl is optional: an https link, or one of the website's own drawings in /snacks/. */
record SnackRequest(@NotBlank @Size(max = 100) String name,
		@NotBlank @Size(max = 300) String description,
		@NotNull Snack.Kind kind,
		@NotNull @DecimalMin("0.01") @Digits(integer = 4, fraction = 2) BigDecimal price,
		@Pattern(regexp = "(https:/|/snacks)/[^ ]+") @Size(max = 500) String imageUrl,
		@NotNull Boolean available) {
}
