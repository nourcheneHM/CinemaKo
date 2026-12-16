package com.cinema.catalog;

import java.math.BigDecimal;

record SnackDto(Long id, String name, String description, Snack.Kind kind, BigDecimal price, String imageUrl,
		boolean available) {
}
