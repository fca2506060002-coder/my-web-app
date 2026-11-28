package com.example.my_web_app.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LikeRepository {

	private final JdbcTemplate jdbcTemplate;

	public LikeRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public boolean addLike(long userId, long trialId) {
		int updated = jdbcTemplate.update("""
				INSERT INTO likes (user_id, trial_id)
				VALUES (?, ?)
				ON CONFLICT (user_id, trial_id) DO NOTHING
				""", userId, trialId);
		return updated == 1;
	}

	public boolean removeLike(long userId, long trialId) {
		return jdbcTemplate.update(
				"DELETE FROM likes WHERE user_id = ? AND trial_id = ?",
				userId,
				trialId) == 1;
	}

	public boolean exists(long userId, long trialId) {
		Boolean exists = jdbcTemplate.queryForObject("""
				SELECT EXISTS (
				    SELECT 1 FROM likes WHERE user_id = ? AND trial_id = ?
				)
				""", Boolean.class, userId, trialId);
		return Boolean.TRUE.equals(exists);
	}

	public long countByTrialId(long trialId) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM likes WHERE trial_id = ?",
				Long.class,
				trialId);
	}
}
