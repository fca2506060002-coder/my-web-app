package com.example.my_web_app.repository;

import java.sql.SQLException;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseMigrationTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_migration_test");

	private static JdbcTemplate jdbcTemplate;

	@BeforeAll
	static void migrateEmptyPostgreSqlDatabase() {
		POSTGRES.start();
		DataSource dataSource = new DriverManagerDataSource(
				POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
		jdbcTemplate = new JdbcTemplate(dataSource);

		assertThat(jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public'", Integer.class))
				.isZero();

		var result = Flyway.configure()
				.dataSource(dataSource)
				.locations("classpath:db/migration")
				.load()
				.migrate();
		assertThat(result.migrationsExecuted).isEqualTo(7);
	}

	@AfterAll
	static void stopPostgreSqlContainer() {
		POSTGRES.stop();
	}

	@BeforeEach
	void clearMigratedTables() {
		jdbcTemplate.execute("TRUNCATE TABLE comments, votes, likes, trials, users RESTART IDENTITY CASCADE");
	}

	@Test
	void appliesAllMigrationsOnceAndCreatesExactlySixTables() {
		assertThat(jdbcTemplate.queryForObject("SHOW server_version", String.class)).startsWith("17.");
		assertThat(jdbcTemplate.queryForList("""
				SELECT table_name
				FROM information_schema.tables
				WHERE table_schema = 'public'
				  AND table_type = 'BASE TABLE'
				  AND table_name <> 'flyway_schema_history'
				ORDER BY table_name
				""", String.class)).containsExactly("comments", "follows", "likes", "trials", "users", "votes");
		assertThat(jdbcTemplate.queryForList("""
				SELECT version
				FROM flyway_schema_history
				WHERE success = TRUE
				ORDER BY installed_rank
				""", String.class)).containsExactly("1", "2", "3", "4", "5", "6", "7");
		assertThat(jdbcTemplate.queryForObject("""
				SELECT COUNT(*)
				FROM flyway_schema_history
				WHERE version = '1' AND success = TRUE
				""", Integer.class)).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject("""
				SELECT COUNT(*)
				FROM pg_indexes
				WHERE schemaname = 'public' AND indexname = 'idx_likes_trial_id'
				""", Integer.class)).isEqualTo(1);
	}

	@Test
	void declaresExpectedNotNullColumnsAndCompositePrimaryKeys() {
		assertThat(jdbcTemplate.queryForList("""
				SELECT table_name || '.' || column_name
				FROM information_schema.columns
				WHERE table_schema = 'public' AND is_nullable = 'NO'
				  AND table_name IN ('users', 'trials', 'votes', 'likes')
				ORDER BY table_name, ordinal_position
				""", String.class)).containsExactlyInAnyOrder(
				"users.id", "users.username", "users.username_normalized", "users.password_hash", "users.created_at",
				"trials.id", "trials.author_id", "trials.title", "trials.situation", "trials.claim_a",
				"trials.claim_b", "trials.created_at", "trials.category", "trials.allow_comments",
				"votes.user_id", "votes.trial_id", "votes.choice", "votes.created_at", "votes.updated_at",
				"likes.user_id", "likes.trial_id", "likes.created_at");

		assertThat(jdbcTemplate.queryForList("""
				SELECT tc.table_name || '.' ||
				       string_agg(kcu.column_name, ',' ORDER BY kcu.ordinal_position)
				FROM information_schema.table_constraints tc
				JOIN information_schema.key_column_usage kcu
				  ON tc.constraint_name = kcu.constraint_name
				 AND tc.table_schema = kcu.table_schema
				WHERE tc.table_schema = 'public'
				  AND tc.constraint_type = 'PRIMARY KEY'
				  AND tc.table_name IN ('users', 'trials', 'votes', 'likes')
				GROUP BY tc.table_name
				ORDER BY tc.table_name
				""", String.class)).containsExactly(
				"likes.user_id,trial_id", "trials.id", "users.id", "votes.user_id,trial_id");
	}

	@Test
	void acceptsMinimumAndMaximumTextLengths() {
		long minimumUserId = insertUser("u", "u");
        long maximumUserId = insertUser("u".repeat(30), "u".repeat(30));

		long minimumTrialId = insertTrial(minimumUserId, "x", "x", "x", "x");
		long maximumTrialId = insertTrial(maximumUserId,
                "t".repeat(100), "s".repeat(1000), "a".repeat(500), "b".repeat(500));

		assertThat(jdbcTemplate.queryForObject(
				"SELECT char_length(title) FROM trials WHERE id = ?", Integer.class, minimumTrialId)).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject("""
				SELECT char_length(title) + char_length(situation)
				     + char_length(claim_a) + char_length(claim_b)
				FROM trials WHERE id = ?
				""", Integer.class, maximumTrialId)).isEqualTo(2100);
	}

	@Test
	void rejectsInvalidUsernames() {
		assertSqlState("23514", () -> insertUser("", "normalized"), "empty username");
		assertSqlState("23514", () -> insertUser(" \t ", "normalized"), "whitespace-only username");
		assertSqlState("22001", () -> insertUser("x".repeat(31), "normalized"), "username over 30 characters");
		assertSqlState("23514", () -> insertUser("valid", " \t "), "whitespace-only normalized username");
	}

	@Test
	void rejectsOutOfRangeAndWhitespaceOnlyPostText() {
		long authorId = insertUser("author", "author");

		for (TrialTextField field : TrialTextField.values()) {
			assertTrialTextRejected(authorId, field, "", "23514", "empty");
			assertTrialTextRejected(authorId, field, " \t ", "23514", "whitespace-only");
			assertTrialTextRejected(authorId, field, "x".repeat(field.maximumLength + 1),
					"22001", "over maximum length");
		}
	}

	@Test
	void enforcesNotNullAndUniqueConstraints() {
		assertSqlState("23502",
				() -> jdbcTemplate.update("""
						INSERT INTO users (username, username_normalized, password_hash)
						VALUES (NULL, 'normalized', 'password-hash')
						"""),
				"users.username must be NOT NULL");
		long authorId = insertUser("author", "author");
		assertSqlState("23502",
				() -> jdbcTemplate.update("""
						INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category)
						VALUES (?, NULL, 'situation', 'claim a', 'claim b', 'OTHER')
						""", authorId),
				"trials.title must be NOT NULL");
		long trialId = insertTrial(authorId, "title", "situation", "claim a", "claim b");
		assertSqlState("23502",
				() -> jdbcTemplate.update("""
						INSERT INTO votes (user_id, trial_id, choice) VALUES (?, ?, NULL)
						""", authorId, trialId),
				"votes.choice must be NOT NULL");
		assertSqlState("23502",
				() -> jdbcTemplate.update("""
						INSERT INTO likes (user_id, trial_id, created_at) VALUES (?, ?, NULL)
						""", authorId, trialId),
				"likes.created_at must be NOT NULL");

		assertSqlState("23505", () -> insertUser("other-name", "author"),
				"username_normalized must be unique");
	}

	@Test
	void enforcesCompositePrimaryKeysForVotesAndLikes() {
		long authorId = insertUser("author", "author");
		long voterId = insertUser("voter", "voter");
		long trialId = insertTrial(authorId, "title", "situation", "claim a", "claim b");
		long secondTrialId = insertTrial(authorId, "second title", "situation", "claim a", "claim b");
		insertVote(voterId, trialId, "A_BAD");
		insertVote(voterId, secondTrialId, "B_BAD");
		insertLike(voterId, trialId);

		assertSqlState("23505", () -> insertVote(voterId, trialId, "B_BAD"),
				"one vote per user and trial");
		assertSqlState("23505", () -> insertLike(voterId, trialId),
				"one like per user and trial");
	}

	@Test
	void rejectsMissingForeignKeyRowsAndInvalidVoteChoices() {
		long authorId = insertUser("author", "author");
		long voterId = insertUser("voter", "voter");
		long trialId = insertTrial(authorId, "title", "situation", "claim a", "claim b");

		assertSqlState("23503",
				() -> insertTrial(Long.MAX_VALUE, "title", "situation", "claim a", "claim b"),
				"trials.author_id foreign key");
		assertSqlState("23503", () -> insertVote(Long.MAX_VALUE, trialId, "A_BAD"),
				"votes.user_id foreign key");
		assertSqlState("23503", () -> insertVote(voterId, Long.MAX_VALUE, "A_BAD"),
				"votes.trial_id foreign key");
		assertSqlState("23503", () -> insertLike(Long.MAX_VALUE, trialId),
				"likes.user_id foreign key");
		assertSqlState("23503", () -> insertLike(voterId, Long.MAX_VALUE),
				"likes.trial_id foreign key");
		assertSqlState("23514", () -> insertVote(voterId, trialId, "INVALID"),
				"votes.choice check constraint");
	}

	@Test
	void cascadesTrialDeletionToVotesAndLikes() {
		long authorId = insertUser("author", "author");
		long voterId = insertUser("voter", "voter");
		long trialId = insertTrial(authorId, "title", "situation", "claim a", "claim b");
		insertVote(voterId, trialId, "NEITHER");
		insertLike(voterId, trialId);

		assertThat(jdbcTemplate.update("DELETE FROM trials WHERE id = ?", trialId)).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM votes WHERE trial_id = ?", Integer.class, trialId)).isZero();
		assertThat(jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM likes WHERE trial_id = ?", Integer.class, trialId)).isZero();
	}

	private void assertTrialTextRejected(
			long authorId, TrialTextField field, String value, String sqlState, String reason) {
		assertSqlState(sqlState, () -> {
			String title = "valid";
			String situation = "valid";
			String claimA = "valid";
			String claimB = "valid";
			switch (field) {
				case TITLE -> title = value;
				case SITUATION -> situation = value;
				case CLAIM_A -> claimA = value;
				case CLAIM_B -> claimB = value;
			}
			insertTrial(authorId, title, situation, claimA, claimB);
		}, field + " rejects " + reason);
	}

	private long insertUser(String username, String normalizedUsername) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES (?, ?, 'test-hash')
				RETURNING id
				""", Long.class, username, normalizedUsername);
	}

	private long insertTrial(long authorId, String title, String situation, String claimA, String claimB) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category)
				VALUES (?, ?, ?, ?, ?, 'OTHER')
				RETURNING id
				""", Long.class, authorId, title, situation, claimA, claimB);
	}

	private void insertVote(long userId, long trialId, String choice) {
		jdbcTemplate.update("INSERT INTO votes (user_id, trial_id, choice) VALUES (?, ?, ?)",
				userId, trialId, choice);
	}

	private void insertLike(long userId, long trialId) {
		jdbcTemplate.update("INSERT INTO likes (user_id, trial_id) VALUES (?, ?)", userId, trialId);
	}

	private static void assertSqlState(String expectedSqlState, Runnable statement, String description) {
		assertThatThrownBy(statement::run)
				.as(description)
				.isInstanceOf(DataIntegrityViolationException.class)
				.satisfies(error -> assertThat(findSqlState(error)).isEqualTo(expectedSqlState));
	}

	private static String findSqlState(Throwable error) {
		for (Throwable cause = error; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sqlException) {
				return sqlException.getSQLState();
			}
		}
		return null;
	}

	private enum TrialTextField {
		TITLE(100),
		SITUATION(1000),
		CLAIM_A(500),
		CLAIM_B(500);

		private final int maximumLength;

		TrialTextField(int maximumLength) {
			this.maximumLength = maximumLength;
		}
	}
}
