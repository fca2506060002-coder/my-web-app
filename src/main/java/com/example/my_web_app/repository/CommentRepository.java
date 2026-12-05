package com.example.my_web_app.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.example.my_web_app.model.TrialComment;

@Repository
public class CommentRepository {

	private static final String FIND_BY_TRIAL_ID_SQL = """
			SELECT c.id, u.username AS author_name, c.body, c.created_at
			FROM comments c
			JOIN users u ON u.id = c.author_id
			WHERE c.trial_id = ?
			ORDER BY c.created_at, c.id
			""";

	private static final String INSERT_COMMENT_SQL = """
			INSERT INTO comments (trial_id, author_id, body)
			VALUES (?, ?, ?)
			""";

	private static final RowMapper<TrialComment> COMMENT_ROW_MAPPER = CommentRepository::mapComment;

	private final JdbcTemplate jdbcTemplate;

	public CommentRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public List<TrialComment> findByTrialId(long trialId) {
		return jdbcTemplate.query(FIND_BY_TRIAL_ID_SQL, COMMENT_ROW_MAPPER, trialId);
	}

	public void save(long trialId, long authorId, String body) {
		jdbcTemplate.update(INSERT_COMMENT_SQL, trialId, authorId, body);
	}

	private static TrialComment mapComment(ResultSet resultSet, int rowNumber) throws SQLException {
		return new TrialComment(
				resultSet.getLong("id"),
				resultSet.getString("author_name"),
				resultSet.getString("body"),
				resultSet.getObject("created_at", OffsetDateTime.class));
	}
}
