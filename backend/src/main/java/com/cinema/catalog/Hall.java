package com.cinema.catalog;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "halls")
public class Hall {

	@Id
	private Long id;

	private String name;

}
