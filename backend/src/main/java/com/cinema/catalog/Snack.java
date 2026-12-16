package com.cinema.catalog;

import java.math.BigDecimal;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "snacks")
public class Snack {

	/** Loyalty points can pay for a SNACK, not for a COMBO. */
	public enum Kind { SNACK, COMBO }

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String name;

	private String description;

	@Enumerated(EnumType.STRING)
	private Kind kind;

	private BigDecimal price;

	private String imageUrl;

	private boolean available;

	void update(SnackRequest request) {
		name = request.name();
		description = request.description();
		kind = request.kind();
		price = request.price();
		imageUrl = request.imageUrl();
		available = request.available();
	}

	SnackDto toDto() {
		return new SnackDto(id, name, description, kind, price, imageUrl, available);
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public Kind getKind() {
		return kind;
	}

	public BigDecimal getPrice() {
		return price;
	}

	public boolean isAvailable() {
		return available;
	}

}
