package com.example.my_web_app.repository;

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

	private final JdbcTemplate jdbcTemplate;

	public VoteRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public int upsertVote(long userId, long trialId, String choice) {
		return jdbcTemplate.update(UPSERT_VOTE_SQL, userId, trialId, choice);
	}
}
