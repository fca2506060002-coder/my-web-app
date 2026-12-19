package com.example.my_web_app.repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.sql.DataSource;

import com.example.my_web_app.model.TrialCategory;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

class TrialRepositoryTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_repository_test");

	private static JdbcTemplate jdbcTemplate;
	private long authorId;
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
	static void stopPostgreSqlContainer() {
		POSTGRES.stop();
	}

	@BeforeEach
	void clearTablesAndCreateAuthor() {
		jdbcTemplate.execute("TRUNCATE TABLE votes, likes, trials, users RESTART IDENTITY CASCADE");
		authorId = jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES ('test-author', 'test-author', 'test-hash')
				RETURNING id
				""", Long.class);
		trialRepository = new TrialRepository(jdbcTemplate);
	}

	@Test
	void returnsEveryTrialInNewestOrderAcrossPagesOfAtMostTen() {
		List<TrialPosition> expected = insertTrials(23);
		expected.sort(Comparator.comparing(TrialPosition::createdAt)
				.thenComparingLong(TrialPosition::id)
				.reversed());

		var firstPage = trialRepository.findNewestTrials(null, null, 10);
		var secondPage = trialRepository.findNewestTrials(
				firstPage.get(firstPage.size() - 1).createdAt(),
				firstPage.get(firstPage.size() - 1).id(), 10);
		var thirdPage = trialRepository.findNewestTrials(
				secondPage.get(secondPage.size() - 1).createdAt(),
				secondPage.get(secondPage.size() - 1).id(), 10);

		assertThat(firstPage).hasSize(10);
		assertThat(secondPage).hasSize(10);
		assertThat(thirdPage).hasSize(3);
		assertPageMatches(firstPage, expected.subList(0, 10));
		assertPageMatches(secondPage, expected.subList(10, 20));
		assertPageMatches(thirdPage, expected.subList(20, 23));
		assertThat(java.util.stream.Stream.of(firstPage, secondPage, thirdPage)
				.flatMap(List::stream)
				.map(trial -> trial.id())
				.toList())
				.containsExactlyElementsOf(expected.stream().map(TrialPosition::id).toList())
				.doesNotHaveDuplicates();
	}

	@Test
	void returnsNoTrialsWhenThereAreNone() {
		assertThat(trialRepository.findNewestTrials(null, null, 10)).isEmpty();
	}

	@Test
	void findsTrialAuthorIdAndReturnsEmptyForUnknownTrial() {
		long trialId = trialRepository.saveTrial(
				authorId, "title", "situation", "claim A", "claim B", TrialCategory.OTHER, true);

		assertThat(trialRepository.findAuthorIdByTrialId(trialId)).contains(authorId);
		assertThat(trialRepository.findAuthorIdByTrialId(Long.MAX_VALUE)).isEmpty();
	}

	@Test
	void savesTrialUsingParameterizedValuesAndReturnsGeneratedId() {
		String title = "A's claim'); DROP TABLE users; --";

		long trialId = trialRepository.saveTrial(
				authorId, title, "situation", "claim A", "claim B", TrialCategory.OTHER, true);

		assertThat(jdbcTemplate.queryForObject(
				"SELECT title FROM trials WHERE id = ?", String.class, trialId))
				.isEqualTo(title);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT author_id FROM trials WHERE id = ?", Long.class, trialId))
				.isEqualTo(authorId);
	}

	@Test
	void returnsOneFullPageWhenThereAreTenTrials() {
		List<TrialPosition> expected = insertTrials(10);
		expected.sort(newestFirst());

		var firstPage = trialRepository.findNewestTrials(null, null, 10);
		var nextPage = trialRepository.findNewestTrials(
				firstPage.get(firstPage.size() - 1).createdAt(),
				firstPage.get(firstPage.size() - 1).id(), 10);

		assertThat(firstPage).hasSize(10);
		assertPageMatches(firstPage, expected);
		assertThat(nextPage).isEmpty();
	}

	@Test
	void returnsOneTrialOnTheSecondPageWhenThereAreElevenTrials() {
		List<TrialPosition> expected = insertTrials(11);
		expected.sort(newestFirst());

		var firstPage = trialRepository.findNewestTrials(null, null, 10);
		var secondPage = trialRepository.findNewestTrials(
				firstPage.get(firstPage.size() - 1).createdAt(),
				firstPage.get(firstPage.size() - 1).id(), 10);

		assertThat(firstPage).hasSize(10);
		assertThat(secondPage).hasSize(1);
		assertPageMatches(firstPage, expected.subList(0, 10));
		assertPageMatches(secondPage, expected.subList(10, 11));
		assertThat(java.util.stream.Stream.concat(firstPage.stream(), secondPage.stream())
				.map(trial -> trial.id())
				.toList())
				.containsExactlyElementsOf(expected.stream().map(TrialPosition::id).toList())
				.doesNotHaveDuplicates();
		assertThat(trialRepository.findNewestTrials(
				secondPage.get(0).createdAt(), secondPage.get(0).id(), 10)).isEmpty();
	}

	private void assertPageMatches(List<?> actual, List<TrialPosition> expected) {
		assertThat(actual).extracting("createdAt")
				.containsExactlyElementsOf(expected.stream().map(TrialPosition::createdAt).toList());
		assertThat(actual).extracting("id")
				.containsExactlyElementsOf(expected.stream().map(TrialPosition::id).toList());
	}

	private Comparator<TrialPosition> newestFirst() {
		return Comparator.comparing(TrialPosition::createdAt)
				.thenComparingLong(TrialPosition::id)
				.reversed();
	}

	private List<TrialPosition> insertTrials(int count) {
		List<TrialPosition> trials = new ArrayList<>();
		OffsetDateTime firstTimestamp = OffsetDateTime.of(2026, 11, 1, 0, 0, 0, 0, ZoneOffset.UTC);
		for (int index = 0; index < count; index++) {
			OffsetDateTime createdAt = firstTimestamp.plusSeconds(index / 4);
			long id = jdbcTemplate.queryForObject("""
					INSERT INTO trials (author_id, title, situation, claim_a, claim_b, created_at, category)
					VALUES (?, ?, 'situation', 'claim a', 'claim b', ?, 'OTHER')
					RETURNING id
					""", Long.class, authorId, "trial-" + index, createdAt);
			trials.add(new TrialPosition(id, createdAt));
		}
		return trials;
	}

	private record TrialPosition(long id, OffsetDateTime createdAt) {
	}
}
