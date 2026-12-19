package com.example.my_web_app.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class MyPageAndDeletionServiceTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_my_page_service_test");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private MyPageService myPageService;

	private long ownerId;
	private long otherUserId;
	private long ownerTrialId;
	private long otherTrialId;

	@DynamicPropertySource
	static void registerPostgresProperties(DynamicPropertyRegistry registry) {
		POSTGRES.start();
		registry.add("testcontainers.postgresql.jdbc-url", POSTGRES::getJdbcUrl);
		registry.add("testcontainers.postgresql.username", POSTGRES::getUsername);
		registry.add("testcontainers.postgresql.password", POSTGRES::getPassword);
	}

	@BeforeEach
	void setUp() {
		jdbcTemplate.execute("TRUNCATE TABLE votes, likes, trials, users RESTART IDENTITY CASCADE");
		ownerId = createUser("owner");
		otherUserId = createUser("other");
		ownerTrialId = createTrial(ownerId, "owner trial");
		otherTrialId = createTrial(otherUserId, "other trial");
		jdbcTemplate.update(
				"INSERT INTO votes (user_id, trial_id, choice) VALUES (?, ?, 'A_BAD')",
				otherUserId,
				ownerTrialId);
		jdbcTemplate.update(
				"INSERT INTO likes (user_id, trial_id) VALUES (?, ?)",
				otherUserId,
				ownerTrialId);
	}

	@Test
	void returnsOnlyTheAuthenticatedUsersNameAndTrials() {
		var myPage = myPageService.getMyPage(ownerId);

		assertThat(myPage.username()).isEqualTo("owner");
		assertThat(myPage.trials())
				.extracting(trial -> trial.title())
				.containsExactly("owner trial");
	}

	@Test
	void deletesOwnersTrialAndCascadesVotesAndLikes() {
		myPageService.deleteTrial(ownerId, ownerTrialId);

		assertThat(count("trials", ownerTrialId)).isZero();
		assertThat(count("votes", ownerTrialId)).isZero();
		assertThat(count("likes", ownerTrialId)).isZero();
		assertThat(myPageService.getMyPage(ownerId).trials()).isEmpty();
	}

	@Test
	void rejectsDeletingAnotherUsersTrialWithoutChangingRelatedData() {
		assertThatThrownBy(() -> myPageService.deleteTrial(ownerId, otherTrialId))
				.isInstanceOf(ResponseStatusException.class)
				.extracting("statusCode")
				.isEqualTo(org.springframework.http.HttpStatus.FORBIDDEN);

		assertThat(count("trials", otherTrialId)).isEqualTo(1);
		assertThat(count("votes", otherTrialId)).isZero();
		assertThat(count("likes", otherTrialId)).isZero();
	}

	@Test
	void reportsMissingTrialAsNotFound() {
		assertThatThrownBy(() -> myPageService.deleteTrial(ownerId, Long.MAX_VALUE))
				.isInstanceOf(ResponseStatusException.class)
				.extracting("statusCode")
				.isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
	}

	private long createUser(String username) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES (?, ?, 'test-password-hash')
				RETURNING id
				""", Long.class, username, username);
	}

	private long createTrial(long authorId, String title) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category)
				VALUES (?, ?, 'situation', 'claim a', 'claim b', 'OTHER')
				RETURNING id
				""", Long.class, authorId, title);
	}

	private int count(String table, long trialId) {
		String idColumn = table.equals("trials") ? "id" : "trial_id";
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM " + table + " WHERE " + idColumn + " = ?",
				Integer.class,
				trialId);
	}
}
