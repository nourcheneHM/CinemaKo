package com.cinema.auth;

import java.util.UUID;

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

	public enum Role { CUSTOMER, STAFF, ADMIN }

	// Lower case, like the language codes the website uses
	public enum Language { en, fr, ar }

	public enum Theme { system, light, dark }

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
	private Language language = Language.fr;

	@Enumerated(EnumType.STRING)
	private Theme theme = Theme.system;

	private int tokenVersion;

	private boolean emailVerified;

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

	/** Only after a link sent to this address was used. */
	void setEmail(String email) {
		this.email = email;
		verifyEmail();
	}

	boolean isEmailVerified() {
		return emailVerified;
	}

	void verifyEmail() {
		emailVerified = true;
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

	/** Logins carry the role, so the old ones must end. */
	void setRole(Role role) {
		this.role = role;
		endAllLogins();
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

	Theme getTheme() {
		return theme;
	}

	/** What is null stays as it is. */
	void setPreferences(Language language, Theme theme) {
		this.language = language == null ? this.language : language;
		this.theme = theme == null ? this.theme : theme;
	}

	void updateProfile(String name, String phone) {
		this.name = name;
		this.phone = phone;
	}

	int getTokenVersion() {
		return tokenVersion;
	}

	/** Every token given out before this stops working. */
	void endAllLogins() {
		tokenVersion++;
	}

	/**
	 * Nothing personal stays, and nobody can log in: no password matches this hash. The address is random, because
	 * addresses are unique and someone could register a predictable one first, which would block the deletion.
	 */
	void anonymise() {
		email = "deleted-" + UUID.randomUUID() + Mailer.NO_MAILBOX;
		passwordHash = "deleted";
		updateProfile(null, null);
		setPreferences(Language.fr, Theme.system);
		setRole(Role.CUSTOMER);
	}

}
