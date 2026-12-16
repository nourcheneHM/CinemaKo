package com.cinema.auth;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByEmail(String email);

	/** Without deleted accounts. Admins and staff come first. */
	@Query("select u from User u where u.email not like '%@deleted.invalid' order by case when u.role = CUSTOMER then 1 else 0 end, u.email")
	List<User> findActive();

	@Query("select u.tokenVersion from User u where u.id = :id")
	Optional<Integer> findTokenVersion(Long id);

	/** Makes requests of the same user wait for each other until the caller's transaction ends. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.id = :id")
	Optional<User> findLockedById(Long id);

	/** For booking, and for whatever else sends emails to this user or in their name. */
	default void requireVerifiedEmail(Long id) {
		if (!findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED)).isEmailVerified()) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Confirm your email address first, with the link we sent you");
		}
	}

}
