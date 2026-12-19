package com.example.my_web_app.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.example.my_web_app.model.TrialCategory;
import com.example.my_web_app.model.TrialDetail;
import com.example.my_web_app.model.TrialSummary;

@Repository
public class TrialRepository {

	private static final int MAX_PAGE_SIZE = 10;

	private static final String TRIAL_SUMMARY_SELECT_SQL = """
			SELECT t.id,
			       t.title,
			       t.created_at,
			       t.author_id,
			       u.username AS author_name,
			       t.category,
			       (SELECT COUNT(*) FROM likes l WHERE l.trial_id = t.id) AS like_count
			FROM trials t
			JOIN users u ON u.id = t.author_id
			""";

	private static final String NEWEST_ORDER_AND_LIMIT_SQL = """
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
			       t.author_id,
			       u.username AS author_name,
			       t.category,
			       t.allow_comments,
			       (SELECT COUNT(*) FROM likes l WHERE l.trial_id = t.id) AS like_count
			FROM trials t
			JOIN users u ON u.id = t.author_id
			WHERE t.id = ?
			""";

	private static final String FIND_ALLOW_COMMENTS_BY_ID_SQL = """
			SELECT allow_comments
			FROM trials
			WHERE id = ?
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
			       t.author_id,
			       u.username AS author_name,
			       t.category,
			       (SELECT COUNT(*) FROM likes l WHERE l.trial_id = t.id) AS like_count
			FROM trials t
			JOIN users u ON u.id = t.author_id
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
			INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category, allow_comments)
			VALUES (?, ?, ?, ?, ?, ?, ?)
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
		return findNewestTrialsPage(null, cursorCreatedAt, cursorId, pageSize);
	}

	/**
	 * Returns one page of trials in newest-first order. A null category means all categories;
	 * null cursor values mean the first page.
	 */
	public TrialPage findNewestTrialsPage(
			TrialCategory category, OffsetDateTime cursorCreatedAt, Long cursorId, int pageSize) {
		if ((cursorCreatedAt == null) != (cursorId == null)) {
			throw new IllegalArgumentException("Both cursor values must be provided together.");
		}
		if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
			throw new IllegalArgumentException("Page size must be between 1 and 10.");
		}

		List<String> conditions = new ArrayList<>();
		List<Object> arguments = new ArrayList<>();
		if (category != null) {
			conditions.add("t.category = ?");
			arguments.add(category.code());
		}
		if (cursorCreatedAt != null) {
			conditions.add("(t.created_at, t.id) < (?, ?)");
			arguments.add(cursorCreatedAt);
			arguments.add(cursorId);
		}
		arguments.add(pageSize + 1);

		String whereClause = conditions.isEmpty()
				? ""
				: "WHERE " + String.join(" AND ", conditions) + "\n";
		List<TrialSummary> fetchedTrials = jdbcTemplate.query(
				TRIAL_SUMMARY_SELECT_SQL + whereClause + NEWEST_ORDER_AND_LIMIT_SQL,
				TRIAL_SUMMARY_ROW_MAPPER,
				arguments.toArray());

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

	public Optional<Boolean> findAllowCommentsById(long trialId) {
		return jdbcTemplate.query(
						FIND_ALLOW_COMMENTS_BY_ID_SQL,
						(resultSet, rowNumber) -> resultSet.getBoolean("allow_comments"),
						trialId)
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

	public long saveTrial(
			long authorId,
			String title,
			String situation,
			String claimA,
			String claimB,
			TrialCategory category,
			boolean allowComments) {
		return jdbcTemplate.queryForObject(
				INSERT_TRIAL_SQL,
				Long.class,
				authorId,
				title,
				situation,
				claimA,
				claimB,
				category.code(),
				allowComments);
	}

	private static TrialSummary mapTrialSummary(ResultSet resultSet, int rowNumber) throws SQLException {
		return new TrialSummary(
				resultSet.getLong("id"),
				resultSet.getString("title"),
				resultSet.getObject("created_at", OffsetDateTime.class),
				resultSet.getLong("like_count"),
				resultSet.getLong("author_id"),
				resultSet.getString("author_name"),
				mapCategory(resultSet));
	}

	private static TrialDetail mapTrialDetail(ResultSet resultSet, int rowNumber) throws SQLException {
		return new TrialDetail(
				resultSet.getLong("id"),
				resultSet.getString("title"),
				resultSet.getString("situation"),
				resultSet.getString("claim_a"),
				resultSet.getString("claim_b"),
				resultSet.getObject("created_at", OffsetDateTime.class),
				resultSet.getLong("like_count"),
				resultSet.getLong("author_id"),
				resultSet.getString("author_name"),
				mapCategory(resultSet),
				resultSet.getBoolean("allow_comments"));
	}

	private static TrialCategory mapCategory(ResultSet resultSet) throws SQLException {
		String code = resultSet.getString("category");
		return TrialCategory.fromCode(code)
				.orElseThrow(() -> new IllegalStateException("Unknown trial category: " + code));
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
