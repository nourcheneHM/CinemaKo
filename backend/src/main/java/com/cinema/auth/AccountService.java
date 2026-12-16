package com.cinema.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import com.cinema.auth.AccountToken.Purpose;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Everything that changes an existing account. Each change locks the user row first. */
@Service
@Transactional
class AccountService {

	record ResetRequested(String email) {
	}

	private static final Duration LINK_LIFETIME = Duration.ofMinutes(30);
	private static final Duration RESEND_AFTER = Duration.ofMinutes(1);

	private final SecureRandom random = new SecureRandom();
	private final UserRepository users;
	private final AccountTokenRepository tokens;
	private final PasswordEncoder passwordEncoder;
	private final PasswordRules passwordRules;
	private final AuthRateLimiter rateLimiter;
	private final AccountEmails emails;
	private final ApplicationEventPublisher events;

	AccountService(UserRepository users, AccountTokenRepository tokens, PasswordEncoder passwordEncoder,
			PasswordRules passwordRules, AuthRateLimiter rateLimiter, AccountEmails emails,
			ApplicationEventPublisher events) {
		this.users = users;
		this.tokens = tokens;
		this.passwordEncoder = passwordEncoder;
		this.passwordRules = passwordRules;
		this.rateLimiter = rateLimiter;
		this.emails = emails;
		this.events = events;
	}

	User updateProfile(Long userId, String name, String phone) {
		var user = lock(userId);
		user.updateProfile(name, phone);
		return user;
	}

	User setPreferences(Long userId, User.Language language, User.Theme theme) {
		var user = lock(userId);
		user.setPreferences(language, theme);
		return user;
	}

	void requestEmailChange(Long userId, String newEmail, String currentPassword) {
		var user = lockAndCheckPassword(userId, currentPassword);
		if (newEmail.equals(user.getEmail())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This is already your email address");
		}
		if (users.findByEmail(newEmail).isPresent()) {
			throw emailTaken();
		}
		emails.confirmNewEmail(user, newEmail, createToken(user, Purpose.CHANGE_EMAIL, newEmail));
		emails.emailChangeNotice(user, newEmail);
	}

	void confirmEmail(String token) {
		var used = useToken(token, Purpose.CHANGE_EMAIL);
		if (users.findByEmail(used.getNewEmail()).isPresent()) {
			throw emailTaken(); // registered by someone since the link was sent
		}
		lock(used.getUserId()).setEmail(used.getNewEmail());
		// A reset link sent to the old address must not work any more
		tokens.deleteAllFor(used.getUserId());
	}

	/** The welcome email, after registering and whenever they ask for it again. */
	void sendVerification(Long userId) {
		var user = lock(userId);
		if (!user.isEmailVerified() && !wasJustSent(user, Purpose.VERIFY_EMAIL)) {
			emails.welcome(user, createToken(user, Purpose.VERIFY_EMAIL, null));
		}
	}

	void verifyEmail(String token) {
		lock(useToken(token, Purpose.VERIFY_EMAIL).getUserId()).verifyEmail();
	}

	/** Staff can only scan tickets and pickup codes, see SecurityConfig. Nobody becomes or stops being an admin here. */
	void setStaff(Long userId, boolean staff) {
		var user = users.findLockedById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (user.getRole() == User.Role.ADMIN) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The role of an admin can't change here");
		}
		// Otherwise anyone could register a colleague's address and wait
		if (staff && !user.isEmailVerified()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This person hasn't confirmed their email address yet");
		}
		user.setRole(staff ? User.Role.STAFF : User.Role.CUSTOMER);
	}

	void changePassword(Long userId, String currentPassword, String newPassword) {
		setPassword(lockAndCheckPassword(userId, currentPassword), newPassword);
	}

	// Runs in the background, so the answer takes equally long whether or not the email exists
	@Async
	@EventListener
	void sendResetLink(ResetRequested event) {
		users.findByEmail(event.email()).ifPresent(user -> {
			lock(user.getId());
			if (!wasJustSent(user, Purpose.RESET_PASSWORD)) {
				emails.resetLink(user, createToken(user, Purpose.RESET_PASSWORD, null));
			}
		});
	}

	/** A rejected password rolls everything back, so the link can be used again. */
	void resetPassword(String token, String newPassword) {
		var user = lock(useToken(token, Purpose.RESET_PASSWORD).getUserId());
		setPassword(user, newPassword);
		user.verifyEmail(); // the link was sent to this address
	}

	void logOutEverywhere(Long userId) {
		lock(userId).endAllLogins();
	}

	/** Paid bookings must be kept, so the user row stays too, with nothing personal left in it. */
	void delete(Long userId, String currentPassword) {
		var user = lockAndCheckPassword(userId, currentPassword);
		if (user.getRole() == User.Role.ADMIN) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Admin accounts can't be deleted here");
		}
		user.anonymise();
		tokens.deleteAllFor(userId);
		events.publishEvent(new AccountDeleted(userId));
	}

	private void setPassword(User user, String newPassword) {
		passwordRules.check(newPassword);
		if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a password that differs from your current one");
		}
		user.setPasswordHash(passwordEncoder.encode(newPassword));
		user.endAllLogins();
		// Also cancels an email change that someone else may have started
		tokens.deleteAllFor(user.getId());
		emails.passwordChanged(user);
	}

	private User lock(Long userId) {
		return users.findLockedById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
	}

	/** Every check of one user's password shares one limit, so a stolen login can't be used to guess it. */
	private User lockAndCheckPassword(Long userId, String password) {
		rateLimiter.check("password", userId.toString());
		var user = lock(userId);
		if (!passwordEncoder.matches(password, user.getPasswordHash())) {
			// Not 401: the login itself is fine
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Your current password isn't right");
		}
		return user;
	}

	/** The link sent a moment ago still works; don't let anyone flood an inbox. */
	private boolean wasJustSent(User user, Purpose purpose) {
		return tokens.findByUserIdAndPurpose(user.getId(), purpose)
			.filter(token -> token.getExpiresAt().isAfter(Instant.now().plus(LINK_LIFETIME).minus(RESEND_AFTER)))
			.isPresent();
	}

	private String createToken(User user, Purpose purpose, String newEmail) {
		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		tokens.deleteFor(user.getId(), purpose);
		tokens.save(new AccountToken(user.getId(), purpose, hash(token), newEmail, Instant.now().plus(LINK_LIFETIME)));
		return token;
	}

	private AccountToken useToken(String token, Purpose purpose) {
		String hash = hash(token);
		var found = tokens.findByTokenHashAndPurpose(hash, purpose)
			.filter(candidate -> candidate.getExpiresAt().isAfter(Instant.now()))
			.orElseThrow(AccountService::badLink);
		lock(found.getUserId()); // the user before the token, like every other change, so they can't deadlock
		if (tokens.use(hash) == 0) {
			throw badLink();
		}
		return found;
	}

	private static ResponseStatusException badLink() {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, "This link has expired or was already used");
	}

	private static ResponseStatusException emailTaken() {
		return new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
	}

	// The token is 256 random bits, so a fast hash is enough
	private static String hash(String token) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

}
