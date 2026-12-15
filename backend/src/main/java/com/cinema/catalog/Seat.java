package com.cinema.catalog;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "seats")
public class Seat {

	@Id
	private Long id;

	private Long hallId;

	private String rowLabel;

	private int number;

	@Enumerated(EnumType.STRING)
	private SeatType type;

	/** The other half of a couple seat, otherwise null. */
	private Long pairId;

	private double x;

	private double y;

	private double z;

	public Long getId() {
		return id;
	}

	public String getRowLabel() {
		return rowLabel;
	}

	public int getNumber() {
		return number;
	}

	public SeatType getType() {
		return type;
	}

	public Long getPairId() {
		return pairId;
	}

	public double getX() {
		return x;
	}

	public double getY() {
		return y;
	}

	public double getZ() {
		return z;
	}

}
