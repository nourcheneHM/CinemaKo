package com.cinema.auth;

import java.util.Optional;

import com.cinema.auth.AccountToken.Purpose;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface AccountTokenRepository extends JpaRepository<AccountToken, Long> {

	Optional<AccountToken> findByTokenHashAndPurpose(String tokenHash, Purpose purpose);

	Optional<AccountToken> findByUserIdAndPurpose(Long userId, Purpose purpose);

	/** Returns 1 only for the first use, even when two arrive together. */
	@Modifying
	@Query("delete from AccountToken t where t.tokenHash = :tokenHash")
	int use(String tokenHash);

	@Modifying
	@Query("delete from AccountToken t where t.userId = :userId and t.purpose = :purpose")
	void deleteFor(Long userId, Purpose purpose);

	@Modifying
	@Query("delete from AccountToken t where t.userId = :userId")
	void deleteAllFor(Long userId);

}
