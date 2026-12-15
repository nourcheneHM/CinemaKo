package com.cinema.catalog;

import java.math.BigDecimal;
import java.math.RoundingMode;

public enum SeatType {

	STANDARD("1.00"), VIP("1.50"), COUPLE("1.25"), WHEELCHAIR("1.00");

	private final BigDecimal multiplier;

	SeatType(String multiplier) {
		this.multiplier = new BigDecimal(multiplier);
	}

	public BigDecimal price(BigDecimal basePrice) {
		return basePrice.multiply(multiplier).setScale(2, RoundingMode.HALF_UP);
	}

}
