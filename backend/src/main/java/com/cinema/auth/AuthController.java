package com.cinema.auth;

import java.nio.charset.StandardCharsets;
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
			@NotBlank @Size(min = 8, max = 72) String password) {
	}

	record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {
	}

	record TokenResponse(String token) {
	}

	private final UserRepository users;
	private final PasswordEncoder passwordEncoder;
	private final JwtEncoder jwtEncoder;
	private final AuthRateLimiter rateLimiter;
	private final ApplicationEventPublisher events;
	private final String dummyHash;

	AuthController(UserRepository users, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder,
			AuthRateLimiter rateLimiter, ApplicationEventPublisher events) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.jwtEncoder = jwtEncoder;
		this.rateLimiter = rateLimiter;
		this.events = events;
		this.dummyHash = passwordEncoder.encode("no such user");
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	TokenResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
		limitRate("register", http);
		// BCrypt's limit is 72 bytes, and @Size counts characters
		if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is too long");
		}
		var user = new User(normalize(request.email()), passwordEncoder.encode(request.password()), User.Role.CUSTOMER);
		try {
			users.saveAndFlush(user);
		}
		catch (DataIntegrityViolationException e) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
		}
		events.publishEvent(new WelcomeEmail.Registered(normalize(request.email())));
		return issueToken(user);
	}

	@PostMapping("/login")
	TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
		limitRate("login", http);
		var user = users.findByEmail(normalize(request.email())).orElse(null);
		// Always compare a hash, so response time doesn't reveal which emails exist
		String hash = user == null ? dummyHash : user.getPasswordHash();
		if (!passwordEncoder.matches(request.password(), hash) || user == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email or password");
		}
		return issueToken(user);
	}

	private void limitRate(String action, HttpServletRequest http) {
		if (!rateLimiter.tryAcquire(action, http.getRemoteAddr())) {
			throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts, try again in a minute");
		}
	}

	private TokenResponse issueToken(User user) {
		Instant now = Instant.now();
		var claims = JwtClaimsSet.builder()
			.subject(user.getId().toString())
			.claim("role", user.getRole().name())
			.issuedAt(now)
			.expiresAt(now.plus(TOKEN_LIFETIME))
			.build();
		var header = JwsHeader.with(MacAlgorithm.HS256).build();
		return new TokenResponse(jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue());
	}

	private static String normalize(String email) {
		return email.toLowerCase(Locale.ROOT);
	}

}
