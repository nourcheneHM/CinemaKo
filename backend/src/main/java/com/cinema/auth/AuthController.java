package com.cinema.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
class AuthController {

	private static final Duration TOKEN_LIFETIME = Duration.ofMinutes(60);

	record RegisterRequest(@NotBlank @Email @Size(max = 254) String email,
			@NotBlank @Size(max = 72) String password, User.Language language, User.Theme theme) {
	}

	record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {
	}

	record ForgotPasswordRequest(@NotBlank @Email @Size(max = 254) String email) {
	}

	record ResetPasswordRequest(@NotBlank @Size(max = 100) String token, @NotBlank @Size(max = 72) String newPassword,
			@NotBlank @Size(max = 72) String confirmPassword) {
	}

	record LinkRequest(@NotBlank @Size(max = 100) String token) {
	}

	record TokenResponse(String token) {
	}

	private final UserRepository users;
	private final PasswordEncoder passwordEncoder;
	private final JwtEncoder jwtEncoder;
	private final AuthRateLimiter rateLimiter;
	private final PasswordRules passwordRules;
	private final AccountService accounts;
	private final ApplicationEventPublisher events;
	private final String dummyHash;

	AuthController(UserRepository users, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder,
			AuthRateLimiter rateLimiter, PasswordRules passwordRules, AccountService accounts,
			ApplicationEventPublisher events) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.jwtEncoder = jwtEncoder;
		this.rateLimiter = rateLimiter;
		this.passwordRules = passwordRules;
		this.accounts = accounts;
		this.events = events;
		this.dummyHash = passwordEncoder.encode("no such user");
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	TokenResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
		limitRate("register", http);
		passwordRules.check(request.password());
		var user = new User(normalize(request.email()), passwordEncoder.encode(request.password()), User.Role.CUSTOMER);
		user.setPreferences(request.language(), request.theme());
		try {
			users.saveAndFlush(user);
		}
		catch (DataIntegrityViolationException e) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
		}
		accounts.sendVerification(user.getId());
		return issueToken(user);
	}

	@PostMapping("/login")
	TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
		limitRate("login", http);
		String email = normalize(request.email());
		// Also per account, against guessing one password from many addresses. Counted for unknown emails too.
		rateLimiter.check("login-account", email);
		var user = users.findByEmail(email).orElse(null);
		// Always compare a hash, so response time doesn't reveal which emails exist
		String hash = user == null ? dummyHash : user.getPasswordHash();
		if (!passwordEncoder.matches(request.password(), hash) || user == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email or password");
		}
		return issueToken(user);
	}

	/** Always the same answer, so it doesn't reveal which emails exist. */
	@PostMapping("/forgot-password")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest http) {
		limitRate("forgot-password", http);
		events.publishEvent(new AccountService.ResetRequested(normalize(request.email())));
	}

	@PostMapping("/reset-password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void resetPassword(@Valid @RequestBody ResetPasswordRequest request, HttpServletRequest http) {
		limitRate("reset-password", http);
		requireSame(request.newPassword(), request.confirmPassword());
		accounts.resetPassword(request.token(), request.newPassword());
	}

	@PostMapping("/confirm-email")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void confirmEmail(@Valid @RequestBody LinkRequest request, HttpServletRequest http) {
		limitRate("confirm-email", http);
		accounts.confirmEmail(request.token());
	}

	/** The link from the welcome email. */
	@PostMapping("/verify-email")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void verifyEmail(@Valid @RequestBody LinkRequest request, HttpServletRequest http) {
		limitRate("verify-email", http);
		accounts.verifyEmail(request.token());
	}

	static void requireSame(String password, String confirmation) {
		if (!password.equals(confirmation)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The two new passwords aren't the same");
		}
	}

	private void limitRate(String action, HttpServletRequest http) {
		rateLimiter.check(action, http.getRemoteAddr());
	}

	private TokenResponse issueToken(User user) {
		Instant now = Instant.now();
		var claims = JwtClaimsSet.builder()
			.subject(user.getId().toString())
			.claim("role", user.getRole().name())
			.claim(SecurityConfig.VERSION_CLAIM, user.getTokenVersion())
			.issuedAt(now)
			.expiresAt(now.plus(TOKEN_LIFETIME))
			.build();
		var header = JwsHeader.with(MacAlgorithm.HS256).build();
		return new TokenResponse(jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue());
	}

	static String normalize(String email) {
		return email.toLowerCase(Locale.ROOT);
	}

}
