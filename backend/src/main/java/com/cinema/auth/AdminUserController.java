package com.cinema.auth;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Access is restricted to ADMIN in SecurityConfig. */
@RestController
@RequestMapping("/api/admin/users")
class AdminUserController {

	record UserDto(Long id, String email, String name, User.Role role, boolean emailVerified) {
	}

	record StaffRequest(@NotNull Boolean staff) {
	}

	private final UserRepository users;
	private final AccountService accounts;

	AdminUserController(UserRepository users, AccountService accounts) {
		this.users = users;
		this.accounts = accounts;
	}

	// shortcut: sends every user and the browser pages through them; page on the server past about 10,000
	@GetMapping
	List<UserDto> list() {
		return users.findActive().stream()
			.map(user -> new UserDto(user.getId(), user.getEmail(), user.getName(), user.getRole(), user.isEmailVerified()))
			.toList();
	}

	@PutMapping("/{id}/staff")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void setStaff(@PathVariable Long id, @Valid @RequestBody StaffRequest request) {
		accounts.setStaff(id, request.staff());
	}

}
