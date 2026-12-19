package com.example.my_web_app.repository;

import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class VoteRepository {

	private static final String UPSERT_VOTE_SQL = """
			INSERT INTO votes (user_id, trial_id, choice)
			VALUES (?, ?, ?)
			ON CONFLICT (user_id, trial_id)
			DO UPDATE SET choice = EXCLUDED.choice, updated_at = CURRENT_TIMESTAMP
			""";

	private static final String FIND_CHOICE_SQL = """
			SELECT choice
			FROM votes
			WHERE user_id = ? AND trial_id = ?
			""";

	private final JdbcTemplate jdbcTemplate;

	public VoteRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public int upsertVote(long userId, long trialId, String choice) {
		return jdbcTemplate.update(UPSERT_VOTE_SQL, userId, trialId, choice);
	}

	/** Returns the user's current vote on the trial (A_BAD, B_BAD or NEITHER), or empty if none. */
	public Optional<String> findChoice(long userId, long trialId) {
		return jdbcTemplate.query(
						FIND_CHOICE_SQL,
						(resultSet, rowNumber) -> resultSet.getString("choice"),
						userId,
						trialId)
				.stream()
				.findFirst();
	}
}
