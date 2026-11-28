package com.example.my_web_app.repository;

import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

	private static final String EXISTS_BY_NORMALIZED_USERNAME_SQL = """
			SELECT EXISTS (
			    SELECT 1
			    FROM users
			    WHERE username_normalized = ?
			)
			""";

	private static final String FIND_BY_NORMALIZED_USERNAME_SQL = """
			SELECT id, username, username_normalized, password_hash
			FROM users
			WHERE username_normalized = ?
			""";

	private static final String INSERT_USER_SQL = """
			INSERT INTO users (username, username_normalized, password_hash)
			VALUES (?, ?, ?)
			RETURNING id
			""";

	private static final String FIND_USERNAME_BY_ID_SQL = """
			SELECT username
			FROM users
			WHERE id = ?
			""";

	private final JdbcTemplate jdbcTemplate;

	public UserRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public boolean existsByUsernameNormalized(String normalizedUsername) {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
				EXISTS_BY_NORMALIZED_USERNAME_SQL,
				Boolean.class,
				normalizedUsername));
	}

	public Optional<UserRecord> findByUsernameNormalized(String normalizedUsername) {
		return jdbcTemplate.query(
						FIND_BY_NORMALIZED_USERNAME_SQL,
						(resultSet, rowNumber) -> new UserRecord(
								resultSet.getLong("id"),
								resultSet.getString("username"),
								resultSet.getString("username_normalized"),
								resultSet.getString("password_hash")),
						normalizedUsername)
				.stream()
				.findFirst();
	}

	public Optional<String> findUsernameById(long userId) {
		return jdbcTemplate.query(FIND_USERNAME_BY_ID_SQL,
						(resultSet, rowNumber) -> resultSet.getString("username"),
						userId)
				.stream()
				.findFirst();
	}

	public long save(String username, String normalizedUsername, String passwordHash) {
		try {
			return jdbcTemplate.queryForObject(
					INSERT_USER_SQL,
					Long.class,
					username,
					normalizedUsername,
					passwordHash);
		} catch (DuplicateKeyException exception) {
			throw new IllegalArgumentException("このユーザー名は既に使われています。", exception);
		}
	}

	public record UserRecord(
			long id,
			String username,
			String normalizedUsername,
			String passwordHash) {
	}
}
