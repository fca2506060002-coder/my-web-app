package com.example.my_web_app.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.example.my_web_app.model.TrialDetail;
import com.example.my_web_app.model.TrialSummary;

@Repository
public class TrialRepository {

	private static final int MAX_PAGE_SIZE = 10;

	private static final String FIND_NEWEST_TRIALS_SQL = """
			SELECT t.id,
			       t.title,
			       t.created_at,
			       (SELECT COUNT(*) FROM likes l WHERE l.trial_id = t.id) AS like_count
			FROM trials t
			ORDER BY t.created_at DESC, t.id DESC
			LIMIT ?
			""";

	private static final String FIND_NEWEST_TRIALS_AFTER_CURSOR_SQL = """
			SELECT t.id,
			       t.title,
			       t.created_at,
			       (SELECT COUNT(*) FROM likes l WHERE l.trial_id = t.id) AS like_count
			FROM trials t
			WHERE (t.created_at, t.id) < (?, ?)
			ORDER BY t.created_at DESC, t.id DESC
			LIMIT ?
			""";

	private static final String FIND_TRIAL_DETAIL_BY_ID_SQL = """
			SELECT t.id,
			       t.title,
			       t.situation,
			       t.claim_a,
			       t.claim_b,
			       t.created_at,
			       (SELECT COUNT(*) FROM likes l WHERE l.trial_id = t.id) AS like_count
			FROM trials t
			WHERE t.id = ?
			""";

	private static final String FIND_TRIAL_AUTHOR_ID_BY_ID_SQL = """
			SELECT author_id
			FROM trials
			WHERE id = ?
			""";

	private static final String FIND_TRIALS_BY_AUTHOR_ID_SQL = """
			SELECT t.id,
			       t.title,
			       t.created_at,
			       (SELECT COUNT(*) FROM likes l WHERE l.trial_id = t.id) AS like_count
			FROM trials t
			WHERE t.author_id = ?
			ORDER BY t.created_at DESC, t.id DESC
			""";

	private static final String DELETE_TRIAL_BY_ID_AND_AUTHOR_ID_SQL = """
			DELETE FROM trials
			WHERE id = ? AND author_id = ?
			""";

	private static final String FIND_TRIAL_VOTE_COUNTS_SQL = """
			SELECT COUNT(*) AS total_votes,
			       COUNT(*) FILTER (WHERE choice = 'A_BAD') AS a_bad_votes,
			       COUNT(*) FILTER (WHERE choice = 'B_BAD') AS b_bad_votes,
			       COUNT(*) FILTER (WHERE choice = 'NEITHER') AS neither_votes
			FROM votes
			WHERE trial_id = ?
			""";

	private static final String INSERT_TRIAL_SQL = """
			INSERT INTO trials (author_id, title, situation, claim_a, claim_b)
			VALUES (?, ?, ?, ?, ?)
			RETURNING id
			""";

	private static final RowMapper<TrialSummary> TRIAL_SUMMARY_ROW_MAPPER =
			TrialRepository::mapTrialSummary;

	private static final RowMapper<TrialDetail> TRIAL_DETAIL_ROW_MAPPER =
			TrialRepository::mapTrialDetail;

	private static final RowMapper<VoteCounts> VOTE_COUNTS_ROW_MAPPER =
			TrialRepository::mapVoteCounts;

	private final JdbcTemplate jdbcTemplate;

	public TrialRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public List<TrialSummary> findNewestTrials(
			OffsetDateTime cursorCreatedAt, Long cursorId, int pageSize) {
		return findNewestTrialsPage(cursorCreatedAt, cursorId, pageSize).trials();
	}

	public TrialPage findNewestTrialsPage(
			OffsetDateTime cursorCreatedAt, Long cursorId, int pageSize) {
		if ((cursorCreatedAt == null) != (cursorId == null)) {
			throw new IllegalArgumentException("Both cursor values must be provided together.");
		}
		if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
			throw new IllegalArgumentException("Page size must be between 1 and 10.");
		}

		int fetchSize = pageSize + 1;
		List<TrialSummary> fetchedTrials;
		if (cursorCreatedAt == null) {
			fetchedTrials = jdbcTemplate.query(
					FIND_NEWEST_TRIALS_SQL, TRIAL_SUMMARY_ROW_MAPPER, fetchSize);
		} else {
			fetchedTrials = jdbcTemplate.query(
					FIND_NEWEST_TRIALS_AFTER_CURSOR_SQL,
					TRIAL_SUMMARY_ROW_MAPPER,
					cursorCreatedAt,
					cursorId,
					fetchSize);
		}

		boolean hasMore = fetchedTrials.size() > pageSize;
		List<TrialSummary> trials = hasMore
				? fetchedTrials.subList(0, pageSize)
				: fetchedTrials;
		return new TrialPage(trials, hasMore);
	}

	public Optional<TrialDetail> findTrialDetailById(long trialId) {
		return jdbcTemplate.query(FIND_TRIAL_DETAIL_BY_ID_SQL, TRIAL_DETAIL_ROW_MAPPER, trialId)
				.stream()
				.findFirst();
	}

	public Optional<Long> findAuthorIdByTrialId(long trialId) {
		return jdbcTemplate.query(
						FIND_TRIAL_AUTHOR_ID_BY_ID_SQL,
						(resultSet, rowNumber) -> resultSet.getLong("author_id"),
						trialId)
				.stream()
				.findFirst();
	}

	public List<TrialSummary> findTrialsByAuthorId(long authorId) {
		return jdbcTemplate.query(FIND_TRIALS_BY_AUTHOR_ID_SQL, TRIAL_SUMMARY_ROW_MAPPER, authorId);
	}

	public boolean deleteTrialByIdAndAuthorId(long trialId, long authorId) {
		return jdbcTemplate.update(DELETE_TRIAL_BY_ID_AND_AUTHOR_ID_SQL, trialId, authorId) == 1;
	}

	public VoteCounts findVoteCountsByTrialId(long trialId) {
		return jdbcTemplate.queryForObject(
				FIND_TRIAL_VOTE_COUNTS_SQL, VOTE_COUNTS_ROW_MAPPER, trialId);
	}

	public long saveTrial(long authorId, String title, String situation, String claimA, String claimB) {
		return jdbcTemplate.queryForObject(
				INSERT_TRIAL_SQL,
				Long.class,
				authorId,
				title,
				situation,
				claimA,
				claimB);
	}

	private static TrialSummary mapTrialSummary(ResultSet resultSet, int rowNumber) throws SQLException {
		return new TrialSummary(
				resultSet.getLong("id"),
				resultSet.getString("title"),
				resultSet.getObject("created_at", OffsetDateTime.class),
				resultSet.getLong("like_count"));
	}

	private static TrialDetail mapTrialDetail(ResultSet resultSet, int rowNumber) throws SQLException {
		return new TrialDetail(
				resultSet.getLong("id"),
				resultSet.getString("title"),
				resultSet.getString("situation"),
				resultSet.getString("claim_a"),
				resultSet.getString("claim_b"),
				resultSet.getObject("created_at", OffsetDateTime.class),
				resultSet.getLong("like_count"));
	}

	private static VoteCounts mapVoteCounts(ResultSet resultSet, int rowNumber) throws SQLException {
		return new VoteCounts(
				resultSet.getLong("total_votes"),
				resultSet.getLong("a_bad_votes"),
				resultSet.getLong("b_bad_votes"),
				resultSet.getLong("neither_votes"));
	}

	public record TrialPage(List<TrialSummary> trials, boolean hasMore) {
		public TrialPage {
			trials = List.copyOf(trials);
		}
	}

	public record VoteCounts(long totalVotes, long aBadVotes, long bBadVotes, long neitherVotes) {
	}
}
