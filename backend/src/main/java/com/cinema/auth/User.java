package com.cinema.auth;

import com.cinema.mail.Mailer;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User {

	public enum Role { CUSTOMER, ADMIN }

	// Lower case, like the language codes the website uses
	public enum Language { en, fr, ar }

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String email;

	private String passwordHash;

	@Enumerated(EnumType.STRING)
	private Role role;

	private String name;

	private String phone;

	@Enumerated(EnumType.STRING)
	private Language language = Language.en;

	private int tokenVersion;

	protected User() {
	}

	public User(String email, String passwordHash, Role role) {
		this.email = email;
		this.passwordHash = passwordHash;
		this.role = role;
	}

	public Long getId() {
		return id;
	}

	public String getEmail() {
		return email;
	}

	void setEmail(String email) {
		this.email = email;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	void setPasswordHash(String passwordHash) {
		this.passwordHash = passwordHash;
	}

	public Role getRole() {
		return role;
	}

	String getName() {
		return name;
	}

	String getPhone() {
		return phone;
	}

	Language getLanguage() {
		return language;
	}

	void updateProfile(String name, String phone, Language language) {
		this.name = name;
		this.phone = phone;
		this.language = language;
	}

	int getTokenVersion() {
		return tokenVersion;
	}

	/** Every token given out before this stops working. */
	void endAllLogins() {
		tokenVersion++;
	}

	/** Nothing personal stays, and nobody can log in: no password matches this hash. */
	void anonymise() {
		email = "deleted-" + id + Mailer.NO_MAILBOX;
		passwordHash = "deleted";
		updateProfile(null, null, Language.en);
		endAllLogins();
	}

}
