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

class VoteRepositoryTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_vote_repository_test");

	private static JdbcTemplate jdbcTemplate;
	private long voterId;
	private long otherVoterId;
	private long trialId;
	private long otherTrialId;
	private VoteRepository voteRepository;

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
	static void stopPostgreSqlContainer() {
		POSTGRES.stop();
	}

	@BeforeEach
	void clearTablesAndCreateTrials() {
		jdbcTemplate.execute("TRUNCATE TABLE votes, likes, trials, users RESTART IDENTITY CASCADE");
		long authorId = createUser("test-author");
		voterId = createUser("test-voter");
		otherVoterId = createUser("other-voter");
		trialId = createTrial(authorId);
		otherTrialId = createTrial(authorId);
		voteRepository = new VoteRepository(jdbcTemplate);
	}

	@Test
	void findsTheUsersChoiceForTheTrial() {
		voteRepository.upsertVote(voterId, trialId, "B_BAD");

		assertThat(voteRepository.findChoice(voterId, trialId)).contains("B_BAD");
	}

	@Test
	void returnsEmptyWhenTheUserHasNotVoted() {
		assertThat(voteRepository.findChoice(voterId, trialId)).isEmpty();
	}

	@Test
	void doesNotReturnAnotherUsersVoteOrAVoteOnAnotherTrial() {
		voteRepository.upsertVote(otherVoterId, trialId, "A_BAD");
		voteRepository.upsertVote(voterId, otherTrialId, "NEITHER");

		assertThat(voteRepository.findChoice(voterId, trialId)).isEmpty();
	}

	@Test
	void returnsTheLatestChoiceAfterTheVoteIsChanged() {
		voteRepository.upsertVote(voterId, trialId, "A_BAD");
		voteRepository.upsertVote(voterId, trialId, "NEITHER");

		assertThat(voteRepository.findChoice(voterId, trialId)).contains("NEITHER");
	}

	private long createUser(String username) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES (?, ?, 'test-hash')
				RETURNING id
				""", Long.class, username, username);
	}

	private long createTrial(long authorId) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category)
				VALUES (?, 'title', 'situation', 'claim a', 'claim b', 'OTHER')
				RETURNING id
				""", Long.class, authorId);
	}
}
