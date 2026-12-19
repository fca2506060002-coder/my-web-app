package com.example.my_web_app.service;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import com.example.my_web_app.repository.TrialRepository;
import com.example.my_web_app.repository.VoteRepository;

import static org.assertj.core.api.Assertions.assertThat;

class VoteConcurrencyIntegrationTest {

	private static final List<String> VALID_CHOICES = List.of("A_BAD", "B_BAD", "NEITHER");
	private static final int CONCURRENT_REQUESTS = 8;
	private static final long TIMEOUT_SECONDS = 10;

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_vote_concurrency_test");

	private static JdbcTemplate jdbcTemplate;

	private long voterId;
	private long trialId;
	private VoteRepository voteRepository;
	private TrialRepository trialRepository;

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
	void clearTablesAndCreateTrial() {
		jdbcTemplate.execute("TRUNCATE TABLE votes, likes, trials, users RESTART IDENTITY CASCADE");
		voteRepository = new VoteRepository(jdbcTemplate);
		trialRepository = new TrialRepository(jdbcTemplate);
		long authorId = createUser("test-author");
		voterId = createUser("test-voter");
		trialId = createTrial(authorId);
	}

	@Test
	void concurrentUpsertsKeepExactlyOneVoteForTheUserAndTrial() throws Exception {
		assertThat(countVotesForVoter()).isZero();

		CountDownLatch ready = new CountDownLatch(CONCURRENT_REQUESTS);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_REQUESTS);
		try {
			List<Future<Integer>> requests = Stream.iterate(0, index -> index + 1)
					.limit(CONCURRENT_REQUESTS)
					.map(index -> executor.submit(() -> {
						String choice = VALID_CHOICES.get(index % VALID_CHOICES.size());
						ready.countDown();
						if (!start.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
							throw new IllegalStateException("Timed out waiting for concurrent vote start.");
						}
						return voteRepository.upsertVote(voterId, trialId, choice);
					}))
					.toList();

			assertThat(ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
					.as("all voting requests are ready before the shared start signal")
					.isTrue();
			start.countDown();
			for (Future<Integer> request : requests) {
				assertThat(request.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isEqualTo(1);
			}
		} finally {
			start.countDown();
			executor.shutdownNow();
			assertThat(executor.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
		}

		assertThat(countVotesForVoter()).isEqualTo(1);
		assertThat(countVotesForTrial()).isEqualTo(1);
		assertThat(findVoterChoice()).isIn(VALID_CHOICES);
	}

	@Test
	void reVotingChangesChoiceWithoutIncreasingVoteCount() {
		assertThat(voteRepository.upsertVote(voterId, trialId, "A_BAD")).isEqualTo(1);
		assertThat(countVotesForVoter()).isEqualTo(1);
		jdbcTemplate.update(
				"UPDATE votes SET updated_at = TIMESTAMPTZ '2000-01-01 00:00:00+00' WHERE user_id = ? AND trial_id = ?",
				voterId,
				trialId);
		assertThat(voteRepository.upsertVote(voterId, trialId, "NEITHER")).isEqualTo(1);

		assertThat(findVoterChoice()).isEqualTo("NEITHER");
		assertThat(countVotesForTrial()).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT updated_at > TIMESTAMPTZ '2000-01-01 00:00:00+00' FROM votes WHERE user_id = ? AND trial_id = ?",
				Boolean.class,
				voterId,
				trialId)).isTrue();
	}

	@Test
	void keepsVotesFromDifferentUsersAsSeparateRows() {
		long secondVoterId = createUser("second-voter");

		assertThat(voteRepository.upsertVote(voterId, trialId, "A_BAD")).isEqualTo(1);
		assertThat(voteRepository.upsertVote(secondVoterId, trialId, "B_BAD")).isEqualTo(1);

		assertThat(countVotesForTrial()).isEqualTo(2);
	}

	@Test
	void aggregatesAllChoicesAndReturnsZeroCountsWhenThereAreNoVotes() {
		assertThat(trialRepository.findVoteCountsByTrialId(trialId))
				.isEqualTo(new TrialRepository.VoteCounts(0, 0, 0, 0));

		voteRepository.upsertVote(voterId, trialId, "A_BAD");
		voteRepository.upsertVote(createUser("second-voter"), trialId, "B_BAD");
		voteRepository.upsertVote(createUser("third-voter"), trialId, "B_BAD");

		assertThat(trialRepository.findVoteCountsByTrialId(trialId))
				.isEqualTo(new TrialRepository.VoteCounts(3, 1, 2, 0));
	}

	@ParameterizedTest
	@MethodSource("validChoices")
	void databaseAcceptsEachChoiceDefinedByTheSchema(String choice) {
		assertThat(voteRepository.upsertVote(voterId, trialId, choice)).isEqualTo(1);
		assertThat(findVoterChoice()).isEqualTo(choice);
		assertThat(countVotesForVoter()).isEqualTo(1);
	}

	private static Stream<Arguments> validChoices() {
		return VALID_CHOICES.stream().map(Arguments::of);
	}

	private int countVotesForVoter() {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM votes WHERE user_id = ? AND trial_id = ?",
				Integer.class, voterId, trialId);
	}

	private int countVotesForTrial() {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM votes WHERE trial_id = ?", Integer.class, trialId);
	}

	private String findVoterChoice() {
		return jdbcTemplate.queryForObject(
				"SELECT choice FROM votes WHERE user_id = ? AND trial_id = ?",
				String.class, voterId, trialId);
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
