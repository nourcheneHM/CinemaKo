package com.cinema.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The logged-in user's own account. */
@RestController
@RequestMapping("/api/me")
class AccountController {

	record ProfileDto(String email, String name, String phone, User.Language language, User.Theme theme) {

		static ProfileDto of(User user) {
			return new ProfileDto(user.getEmail(), user.getName(), user.getPhone(), user.getLanguage(), user.getTheme());
		}

	}

	record ProfileRequest(@Size(max = 100) String name, @Pattern(regexp = "\\+?[0-9 ()-]{6,19}") String phone) {
	}

	/** The switches in the header send only what changed. */
	record PreferencesRequest(User.Language language, User.Theme theme) {
	}

	record EmailRequest(@NotBlank @Email @Size(max = 254) String newEmail,
			@NotBlank @Size(max = 72) String currentPassword) {
	}

	// PasswordRules checks the new password, because it can explain what is wrong with it
	record PasswordRequest(@NotBlank @Size(max = 72) String currentPassword, @NotBlank @Size(max = 72) String newPassword,
			@NotBlank @Size(max = 72) String confirmPassword) {
	}

	record DeleteRequest(@NotBlank @Size(max = 72) String currentPassword,
			@NotNull @Pattern(regexp = "DELETE") String confirmation) {
	}

	private final AccountService accounts;
	private final UserRepository users;

	AccountController(AccountService accounts, UserRepository users) {
		this.accounts = accounts;
		this.users = users;
	}

	@GetMapping
	ProfileDto profile(@AuthenticationPrincipal Jwt jwt) {
		return ProfileDto.of(users.findById(id(jwt)).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED)));
	}

	@PutMapping
	ProfileDto updateProfile(@Valid @RequestBody ProfileRequest request, @AuthenticationPrincipal Jwt jwt) {
		String name = request.name() == null || request.name().isBlank() ? null : request.name().strip();
		return ProfileDto.of(accounts.updateProfile(id(jwt), name, request.phone()));
	}

	@PutMapping("/preferences")
	ProfileDto setPreferences(@RequestBody PreferencesRequest request, @AuthenticationPrincipal Jwt jwt) {
		return ProfileDto.of(accounts.setPreferences(id(jwt), request.language(), request.theme()));
	}

	@PostMapping("/email")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void changeEmail(@Valid @RequestBody EmailRequest request, @AuthenticationPrincipal Jwt jwt) {
		accounts.requestEmailChange(id(jwt), AuthController.normalize(request.newEmail()), request.currentPassword());
	}

	@PostMapping("/password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void changePassword(@Valid @RequestBody PasswordRequest request, @AuthenticationPrincipal Jwt jwt) {
		AuthController.requireSame(request.newPassword(), request.confirmPassword());
		accounts.changePassword(id(jwt), request.currentPassword(), request.newPassword());
	}

	@PostMapping("/logout-all")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void logOutEverywhere(@AuthenticationPrincipal Jwt jwt) {
		accounts.logOutEverywhere(id(jwt));
	}

	@PostMapping("/delete")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@Valid @RequestBody DeleteRequest request, @AuthenticationPrincipal Jwt jwt) {
		accounts.delete(id(jwt), request.currentPassword());
	}

	private static Long id(Jwt jwt) {
		return Long.valueOf(jwt.getSubject());
	}

}
