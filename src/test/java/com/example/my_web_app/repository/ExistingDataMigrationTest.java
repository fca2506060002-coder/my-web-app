package com.example.my_web_app.repository;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Applies V5-V7 to a database that already holds data from V1-V4, the way an existing
 * installation is upgraded, and checks that nothing is lost (spec 002: US1-5, US2-7, SC-006).
 */
class ExistingDataMigrationTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_existing_data_migration_test");

	private static JdbcTemplate jdbcTemplate;
	private static long trialId;

	@BeforeAll
	static void migrateWithExistingData() {
		POSTGRES.start();
		DataSource dataSource = new DriverManagerDataSource(
				POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
		jdbcTemplate = new JdbcTemplate(dataSource);

		flyway(dataSource, "4").migrate();
		long authorId = insertUser("old-author");
		long voterId = insertUser("old-voter");
		trialId = jdbcTemplate.queryForObject("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b)
				VALUES (?, 'old trial', 'situation', 'claim a', 'claim b')
				RETURNING id
				""", Long.class, authorId);
		jdbcTemplate.update("INSERT INTO votes (user_id, trial_id, choice) VALUES (?, ?, 'A_BAD')", voterId, trialId);
		jdbcTemplate.update("INSERT INTO likes (user_id, trial_id) VALUES (?, ?)", voterId, trialId);
		jdbcTemplate.update("INSERT INTO comments (trial_id, author_id, body) VALUES (?, ?, 'old comment')",
				trialId, voterId);

		var result = flyway(dataSource, "latest").migrate();
		assertThat(result.migrationsExecuted).isEqualTo(3);
	}

	@AfterAll
	static void stopPostgreSqlContainer() {
		POSTGRES.stop();
	}

	@Test
	void existingTrialBecomesOtherAndKeepsAcceptingComments() {
		assertThat(jdbcTemplate.queryForObject(
				"SELECT category FROM trials WHERE id = ?", String.class, trialId)).isEqualTo("OTHER");
		assertThat(jdbcTemplate.queryForObject(
				"SELECT allow_comments FROM trials WHERE id = ?", Boolean.class, trialId)).isTrue();
	}

	@Test
	void existingVotesLikesAndCommentsAreKept() {
		assertThat(count("votes")).isEqualTo(1);
		assertThat(count("likes")).isEqualTo(1);
		assertThat(count("comments")).isEqualTo(1);
		assertThat(count("follows")).isZero();
	}

	@Test
	void newTrialsMustNameAValidCategory() {
		long authorId = insertUser("new-author-" + System.nanoTime());

		assertThatThrownBy(() -> jdbcTemplate.update("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b)
				VALUES (?, 'no category', 'situation', 'claim a', 'claim b')
				""", authorId))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category)
				VALUES (?, 'bad category', 'situation', 'claim a', 'claim b', 'XXX')
				""", authorId))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	private static Flyway flyway(DataSource dataSource, String target) {
		return Flyway.configure()
				.dataSource(dataSource)
				.locations("classpath:db/migration")
				.target(target)
				.load();
	}

	private static long insertUser(String username) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES (?, ?, 'test-password-hash')
				RETURNING id
				""", Long.class, username, username);
	}

	private static int count(String table) {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
	}
}
