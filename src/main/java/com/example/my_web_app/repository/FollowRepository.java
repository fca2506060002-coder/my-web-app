package com.example.my_web_app.repository;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.example.my_web_app.model.UserLink;

@Repository
public class FollowRepository {

	// ON CONFLICT DO NOTHING makes a repeated follow a no-op instead of a duplicate-key error.
	private static final String INSERT_FOLLOW_SQL = """
			INSERT INTO follows (follower_id, followed_id)
			VALUES (?, ?)
			ON CONFLICT (follower_id, followed_id) DO NOTHING
			""";

	private static final String DELETE_FOLLOW_SQL = """
			DELETE FROM follows
			WHERE follower_id = ? AND followed_id = ?
			""";

	private static final String EXISTS_FOLLOW_SQL = """
			SELECT EXISTS (
			    SELECT 1
			    FROM follows
			    WHERE follower_id = ? AND followed_id = ?
			)
			""";

	private static final String COUNT_FOLLOWING_SQL = """
			SELECT COUNT(*)
			FROM follows
			WHERE follower_id = ?
			""";

	private static final String COUNT_FOLLOWERS_SQL = """
			SELECT COUNT(*)
			FROM follows
			WHERE followed_id = ?
			""";

	private static final String FIND_FOLLOWING_SQL = """
			SELECT u.id, u.username
			FROM follows f
			JOIN users u ON u.id = f.followed_id
			WHERE f.follower_id = ?
			ORDER BY f.created_at DESC, u.id DESC
			""";

	private static final String FIND_FOLLOWERS_SQL = """
			SELECT u.id, u.username
			FROM follows f
			JOIN users u ON u.id = f.follower_id
			WHERE f.followed_id = ?
			ORDER BY f.created_at DESC, u.id DESC
			""";

	private static final RowMapper<UserLink> USER_LINK_ROW_MAPPER = (resultSet, rowNumber) ->
			new UserLink(resultSet.getLong("id"), resultSet.getString("username"));

	private final JdbcTemplate jdbcTemplate;

	public FollowRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public void follow(long followerId, long followedId) {
		jdbcTemplate.update(INSERT_FOLLOW_SQL, followerId, followedId);
	}

	public void unfollow(long followerId, long followedId) {
		jdbcTemplate.update(DELETE_FOLLOW_SQL, followerId, followedId);
	}

	public boolean isFollowing(long followerId, long followedId) {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
				EXISTS_FOLLOW_SQL, Boolean.class, followerId, followedId));
	}

	public long countFollowing(long userId) {
		return jdbcTemplate.queryForObject(COUNT_FOLLOWING_SQL, Long.class, userId);
	}

	public long countFollowers(long userId) {
		return jdbcTemplate.queryForObject(COUNT_FOLLOWERS_SQL, Long.class, userId);
	}

	public List<UserLink> findFollowing(long userId) {
		return jdbcTemplate.query(FIND_FOLLOWING_SQL, USER_LINK_ROW_MAPPER, userId);
	}

	public List<UserLink> findFollowers(long userId) {
		return jdbcTemplate.query(FIND_FOLLOWERS_SQL, USER_LINK_ROW_MAPPER, userId);
	}
}
