package com.example.my_web_app.service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import com.example.my_web_app.model.BalanceVerdict;
import com.example.my_web_app.model.BalanceView;
import com.example.my_web_app.model.TrialDetail;
import com.example.my_web_app.model.TrialResults;
import com.example.my_web_app.repository.TrialRepository;
import com.example.my_web_app.repository.VoteRepository;

import static org.assertj.core.api.Assertions.assertThat;

class TrialQueryServiceTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_query_service_test");

	private static JdbcTemplate jdbcTemplate;
	private long authorId;
	private long trialId;
	private TrialQueryService trialQueryService;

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
		authorId = createUser("test-author");
		trialId = jdbcTemplate.queryForObject("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b, created_at, category)
				VALUES (?, 'title', 'situation', 'claim a', 'claim b', ?, 'OTHER')
				RETURNING id
				""", Long.class, authorId,
				OffsetDateTime.of(2026, 11, 1, 0, 0, 0, 0, ZoneOffset.UTC));
		trialQueryService = new TrialQueryService(
				new TrialRepository(jdbcTemplate),
				new VoteRepository(jdbcTemplate),
				new BalanceVerdictCalculator());
	}

	@Test
	void returnsPublicTrialDetailWithoutAuthorInformation() {
		TrialDetail detail = trialQueryService.findPublicTrialDetail(trialId).orElseThrow();

		assertThat(detail.id()).isEqualTo(trialId);
		assertThat(detail.title()).isEqualTo("title");
		assertThat(detail.situation()).isEqualTo("situation");
		assertThat(detail.claimA()).isEqualTo("claim a");
		assertThat(detail.claimB()).isEqualTo("claim b");
		assertThat(detail.likeCount()).isZero();
	}

	@Test
	void doesNotCalculatePercentagesWhenThereAreNoVotes() {
		TrialResults results = trialQueryService.findTrialResults(trialId).orElseThrow();

		assertThat(results.totalVotes()).isZero();
		assertThat(results.aBad().voteCount()).isZero();
		assertThat(results.bBad().voteCount()).isZero();
		assertThat(results.neither().voteCount()).isZero();
		assertThat(results.aBad().percentage()).isEmpty();
		assertThat(results.bBad().percentage()).isEmpty();
		assertThat(results.neither().percentage()).isEmpty();
	}

	@Test
	void calculatesOneVoteAsOneHundredPercent() {
		insertVotes("A_BAD", 1);

		TrialResults results = trialQueryService.findTrialResults(trialId).orElseThrow();

		assertThat(results.totalVotes()).isEqualTo(1);
		assertThat(results.aBad().voteCount()).isEqualTo(1);
		assertThat(results.aBad().percentage()).contains(100);
		assertThat(results.bBad().voteCount()).isZero();
		assertThat(results.bBad().percentage()).contains(0);
		assertThat(results.neither().voteCount()).isZero();
		assertThat(results.neither().percentage()).contains(0);
	}

	@Test
	void roundsSevenVotesAcrossThreeChoices() {
		insertVotes("A_BAD", 3);
		insertVotes("B_BAD", 2);
		insertVotes("NEITHER", 2);

		TrialResults results = trialQueryService.findTrialResults(trialId).orElseThrow();

		assertThat(results.totalVotes()).isEqualTo(7);
		assertThat(results.aBad().voteCount()).isEqualTo(3);
		assertThat(results.aBad().percentage()).contains(43);
		assertThat(results.bBad().voteCount()).isEqualTo(2);
		assertThat(results.bBad().percentage()).contains(29);
		assertThat(results.neither().voteCount()).isEqualTo(2);
		assertThat(results.neither().percentage()).contains(29);
	}

	@Test
	void returnsEmptyResultsForUnknownTrialId() {
		assertThat(trialQueryService.findTrialResults(Long.MAX_VALUE)).isEmpty();
	}

	@Test
	void visitorSeesResultsButCannotVote() {
		insertSpecExampleVotes();

		BalanceView balance = trialQueryService.findBalanceView(trialId, null).orElseThrow();

		assertThat(balance.trialId()).isEqualTo(trialId);
		assertThat(balance.canVote()).isFalse();
		assertThat(balance.showResults()).isTrue();
		assertThat(balance.verdict()).isEqualTo(BalanceVerdict.A_BAD);
		assertThat(balance.tiltDegrees()).isEqualTo(-7.2);
		assertThat(balance.myChoice()).isEmpty();
		assertThat(balance.results().totalVotes()).isEqualTo(10);
	}

	@Test
	void authorSeesResultsButCannotVote() {
		insertSpecExampleVotes();

		BalanceView balance = trialQueryService.findBalanceView(trialId, authorId).orElseThrow();

		assertThat(balance.canVote()).isFalse();
		assertThat(balance.showResults()).isTrue();
		assertThat(balance.verdict()).isEqualTo(BalanceVerdict.A_BAD);
		assertThat(balance.tiltDegrees()).isEqualTo(-7.2);
		assertThat(balance.myChoice()).isEmpty();
	}

	@Test
	void loggedInViewerWhoHasNotVotedCanVoteButSeesALevelBalanceWithNoVerdict() {
		insertSpecExampleVotes();
		long viewerId = createUser("not-voted-viewer");

		BalanceView balance = trialQueryService.findBalanceView(trialId, viewerId).orElseThrow();

		assertThat(balance.canVote()).isTrue();
		assertThat(balance.showResults()).isFalse();
		assertThat(balance.verdict()).isEqualTo(BalanceVerdict.NONE);
		assertThat(balance.tiltDegrees()).isZero();
		assertThat(balance.myChoice()).isEmpty();
	}

	@Test
	void loggedInViewerWhoVotedSeesResultsAndTheirOwnChoice() {
		insertSpecExampleVotes();
		long viewerId = createUser("voted-viewer");
		vote(viewerId, "B_BAD");

		BalanceView balance = trialQueryService.findBalanceView(trialId, viewerId).orElseThrow();

		assertThat(balance.canVote()).isTrue();
		assertThat(balance.showResults()).isTrue();
		assertThat(balance.myChoice()).contains("B_BAD");
		assertThat(balance.results().totalVotes()).isEqualTo(11);
		assertThat(balance.verdict()).isEqualTo(BalanceVerdict.A_BAD);
		// A=6, B=3, N=2: 18 x (6 - 3) / 11 = 4.909... -> -4.9
		assertThat(balance.tiltDegrees()).isEqualTo(-4.9);
	}

	@Test
	void changingTheVoteReplacesTheChoiceAndTheVerdict() {
		long viewerId = createUser("changing-viewer");
		vote(viewerId, "A_BAD");
		vote(viewerId, "B_BAD");

		BalanceView balance = trialQueryService.findBalanceView(trialId, viewerId).orElseThrow();

		assertThat(balance.myChoice()).contains("B_BAD");
		assertThat(balance.results().totalVotes()).isEqualTo(1);
		assertThat(balance.verdict()).isEqualTo(BalanceVerdict.B_BAD);
		assertThat(balance.tiltDegrees()).isEqualTo(18.0);
	}

	@Test
	void visitorSeesNoVerdictWhenNobodyHasVoted() {
		BalanceView balance = trialQueryService.findBalanceView(trialId, null).orElseThrow();

		assertThat(balance.showResults()).isTrue();
		assertThat(balance.verdict()).isEqualTo(BalanceVerdict.NONE);
		assertThat(balance.tiltDegrees()).isZero();
		assertThat(balance.results().totalVotes()).isZero();
	}

	@Test
	void returnsEmptyBalanceForUnknownTrialId() {
		assertThat(trialQueryService.findBalanceView(Long.MAX_VALUE, null)).isEmpty();
		assertThat(trialQueryService.findBalanceView(Long.MAX_VALUE, authorId)).isEmpty();
	}

	// A=6, B=2, N=2: the spec US2-1 example (verdict A_BAD, tilt -7.2).
	private void insertSpecExampleVotes() {
		insertVotes("A_BAD", 6);
		insertVotes("B_BAD", 2);
		insertVotes("NEITHER", 2);
	}

	private void insertVotes(String choice, int count) {
		for (int index = 0; index < count; index++) {
			long voterId = createUser(choice.toLowerCase() + "-voter-" + index);
			jdbcTemplate.update(
					"INSERT INTO votes (user_id, trial_id, choice) VALUES (?, ?, ?)",
					voterId, trialId, choice);
		}
	}

	private void vote(long voterId, String choice) {
		new VoteRepository(jdbcTemplate).upsertVote(voterId, trialId, choice);
	}

	private long createUser(String username) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES (?, ?, 'test-hash')
				RETURNING id
				""", Long.class, username, username);
	}
}
