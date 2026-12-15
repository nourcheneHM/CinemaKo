package com.cinema.auth;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** In Java, not SQL, so the password is hashed before it reaches the database or its logs. */
@Component
class V3__Admin_user extends BaseJavaMigration {

	private final PasswordEncoder passwordEncoder;
	private final String password;

	V3__Admin_user(PasswordEncoder passwordEncoder, @Value("${app.admin-password}") String password) {
		this.passwordEncoder = passwordEncoder;
		this.password = password;
	}

	@Override
	public void migrate(Context context) throws Exception {
		if (password.length() < 12) {
			throw new IllegalStateException("ADMIN_PASSWORD must be at least 12 characters");
		}
		try (var insert = context.getConnection().prepareStatement(
				"INSERT INTO users (email, password_hash, role) VALUES ('admin@cinema.local', ?, 'ADMIN')")) {
			insert.setString(1, passwordEncoder.encode(password));
			insert.executeUpdate();
		}
	}

}
