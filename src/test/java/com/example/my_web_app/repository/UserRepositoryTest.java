package com.example.my_web_app.repository;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserRepositoryTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_user_repository_test");

	private static JdbcTemplate jdbcTemplate;
	private UserRepository userRepository;

	@BeforeAll
	static void migrateEmptyPostgreSqlDatabase() {
		POSTGRES.start();
		DataSource dataSource = new DriverManagerDataSource(
				POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
		jdbcTemplate = new JdbcTemplate(dataSource);
		Flyway.configure()
				.dataSource(dataSource)
				.locations("classpath:db/migration")
				.load()
				.migrate();
	}

	@AfterAll
	static void stopPostgresContainer() {
		POSTGRES.stop();
	}

	@BeforeEach
	void clearUsers() {
		jdbcTemplate.execute("TRUNCATE TABLE users RESTART IDENTITY CASCADE");
		userRepository = new UserRepository(jdbcTemplate);
	}

	@Test
	void looksUpUsersByTheirNormalizedUsername() {
		long userId = userRepository.save("Alice", "alice", "encoded-hash");

		assertThat(userRepository.existsByUsernameNormalized("alice")).isTrue();
		assertThat(userRepository.findByUsernameNormalized("alice"))
				.contains(new UserRepository.UserRecord(userId, "Alice", "alice", "encoded-hash"));
		assertThat(userRepository.findByUsernameNormalized("missing")).isEmpty();
	}

	@Test
	void translatesNormalizedUsernameUniqueConstraintToRegistrationError() {
		userRepository.save("Alice", "alice", "first-hash");

		assertThatThrownBy(() -> userRepository.save("ALICE", "alice", "second-hash"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("このユーザー名は既に使われています。");
		assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(1);
	}
}
