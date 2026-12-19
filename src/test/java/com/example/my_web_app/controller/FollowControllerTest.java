package com.example.my_web_app.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;

import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.xpath;

/** Acceptance scenarios for user pages, following, and the follow lists on my page (spec 002, US3). */
@SpringBootTest
@ActiveProfiles("test")
class FollowControllerTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_follow_test");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private WebApplicationContext applicationContext;

	private MockMvc mockMvc;
	private long aliceId;
	private long bobId;
	private UserPrincipal alice;
	private UserPrincipal bob;

	@DynamicPropertySource
	static void registerPostgresProperties(DynamicPropertyRegistry registry) {
		POSTGRES.start();
		registry.add("testcontainers.postgresql.jdbc-url", POSTGRES::getJdbcUrl);
		registry.add("testcontainers.postgresql.username", POSTGRES::getUsername);
		registry.add("testcontainers.postgresql.password", POSTGRES::getPassword);
	}

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(applicationContext)
				.apply(springSecurity())
				.build();
		jdbcTemplate.execute(
				"TRUNCATE TABLE follows, comments, votes, likes, trials, users RESTART IDENTITY CASCADE");
		aliceId = createUser("alice");
		bobId = createUser("bob");
		alice = new UserPrincipal(aliceId, "alice", "alice", "test-password-hash");
		bob = new UserPrincipal(bobId, "bob", "bob", "test-password-hash");
	}

	@Test
	void anyoneCanViewAUserPageWithCountsAndAllTrialsNewestFirst() throws Exception {
		createTrial(aliceId, "older trial", "2026-12-01T10:00:00Z");
		createTrial(aliceId, "newer trial", "2026-12-02T10:00:00Z");
		createTrial(bobId, "bob trial", "2026-12-03T10:00:00Z");
		jdbcTemplate.update("INSERT INTO follows (follower_id, followed_id) VALUES (?, ?)", bobId, aliceId);

		mockMvc.perform(get("/users/{id}", aliceId).accept(MediaType.TEXT_HTML).with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(xpath("//*[@data-testid='profile-username']").string("alice"))
				.andExpect(xpath("//*[@data-testid='following-count']").string("0"))
				.andExpect(xpath("//*[@data-testid='follower-count']").string("1"))
				.andExpect(xpath("count(//li[@class='trial-card'])").number(2.0))
				.andExpect(xpath("(//li[@class='trial-card']//h2/a)[1]").string("newer trial"))
				.andExpect(xpath("(//li[@class='trial-card']//h2/a)[2]").string("older trial"))
				.andExpect(xpath("//*[@data-testid='follow-form']").doesNotExist())
				.andExpect(xpath("//*[@data-testid='unfollow-form']").doesNotExist());
	}

	@Test
	void userPageWithoutTrialsSaysSo() throws Exception {
		mockMvc.perform(get("/users/{id}", aliceId).accept(MediaType.TEXT_HTML).with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(xpath("//p[@class='empty-state']").string("投稿した事件はありません。"));
	}

	@Test
	void followAddsOneRowAndFlipsTheButton() throws Exception {
		mockMvc.perform(get("/users/{id}", aliceId).accept(MediaType.TEXT_HTML).with(user(bob)))
				.andExpect(xpath("//*[@data-testid='follow-form']").exists());

		mockMvc.perform(post("/users/{id}/follow", aliceId).with(user(bob)).with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/users/" + aliceId));

		assertThat(countFollows(bobId, aliceId)).isEqualTo(1);
		mockMvc.perform(get("/users/{id}", aliceId).accept(MediaType.TEXT_HTML).with(user(bob)))
				.andExpect(xpath("//*[@data-testid='unfollow-form']").exists())
				.andExpect(xpath("//*[@data-testid='follow-form']").doesNotExist())
				.andExpect(xpath("//*[@data-testid='follower-count']").string("1"));
	}

	@Test
	void repeatedFollowIsAcceptedAndStaysOneRow() throws Exception {
		mockMvc.perform(post("/users/{id}/follow", aliceId).with(user(bob)).with(csrf()))
				.andExpect(status().is3xxRedirection());
		mockMvc.perform(post("/users/{id}/follow", aliceId).with(user(bob)).with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/users/" + aliceId));

		assertThat(countFollows(bobId, aliceId)).isEqualTo(1);
	}

	@Test
	void unfollowRemovesTheRowAndLowersTheCount() throws Exception {
		jdbcTemplate.update("INSERT INTO follows (follower_id, followed_id) VALUES (?, ?)", bobId, aliceId);

		mockMvc.perform(post("/users/{id}/unfollow", aliceId).with(user(bob)).with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/users/" + aliceId));

		assertThat(countFollows(bobId, aliceId)).isZero();
		mockMvc.perform(get("/users/{id}", aliceId).accept(MediaType.TEXT_HTML).with(user(bob)))
				.andExpect(xpath("//*[@data-testid='follower-count']").string("0"));
	}

	@Test
	void ownUserPageHasNoFollowButtonAndSelfFollowIsRejected() throws Exception {
		mockMvc.perform(get("/users/{id}", aliceId).accept(MediaType.TEXT_HTML).with(user(alice)))
				.andExpect(status().isOk())
				.andExpect(xpath("//*[@data-testid='follow-form']").doesNotExist())
				.andExpect(xpath("//*[@data-testid='unfollow-form']").doesNotExist());

		mockMvc.perform(post("/users/{id}/follow", aliceId).with(user(alice)).with(csrf()))
				.andExpect(status().isBadRequest());

		assertThat(countAllFollows()).isZero();
	}

	@Test
	void anonymousFollowRedirectsToLoginWithoutSaving() throws Exception {
		mockMvc.perform(post("/users/{id}/follow", aliceId).with(anonymous()).with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));
		mockMvc.perform(post("/users/{id}/unfollow", aliceId).with(anonymous()).with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));

		assertThat(countAllFollows()).isZero();
	}

	@Test
	void followWithoutCsrfTokenIsForbidden() throws Exception {
		mockMvc.perform(post("/users/{id}/follow", aliceId).with(user(bob)))
				.andExpect(status().isForbidden());

		assertThat(countAllFollows()).isZero();
	}

	@Test
	void unknownUserIsNotFound() throws Exception {
		long unknownId = bobId + 1000;

		mockMvc.perform(get("/users/{id}", unknownId).accept(MediaType.TEXT_HTML).with(user(bob)))
				.andExpect(status().isNotFound());
		mockMvc.perform(post("/users/{id}/follow", unknownId).with(user(bob)).with(csrf()))
				.andExpect(status().isNotFound());
		mockMvc.perform(post("/users/{id}/unfollow", unknownId).with(user(bob)).with(csrf()))
				.andExpect(status().isNotFound());

		assertThat(countAllFollows()).isZero();
	}

	@Test
	void myPageListsFollowingAndFollowersWithLinksToTheirPages() throws Exception {
		long carolId = createUser("carol");
		jdbcTemplate.update("INSERT INTO follows (follower_id, followed_id) VALUES (?, ?)", bobId, aliceId);
		jdbcTemplate.update("INSERT INTO follows (follower_id, followed_id) VALUES (?, ?)", carolId, bobId);

		mockMvc.perform(get("/me").accept(MediaType.TEXT_HTML).with(user(bob)))
				.andExpect(status().isOk())
				.andExpect(xpath("//*[@data-testid='following-count']").string("1"))
				.andExpect(xpath("//*[@data-testid='follower-count']").string("1"))
				.andExpect(xpath("//*[@data-testid='following-list']/li/a").string("alice"))
				.andExpect(xpath("//*[@data-testid='following-list']/li/a/@href").string("/users/" + aliceId))
				.andExpect(xpath("//*[@data-testid='follower-list']/li/a").string("carol"))
				.andExpect(xpath("//*[@data-testid='follower-list']/li/a/@href").string("/users/" + carolId));
	}

	@Test
	void myPageWithoutFollowsShowsZeroAndEmptyLists() throws Exception {
		mockMvc.perform(get("/me").accept(MediaType.TEXT_HTML).with(user(alice)))
				.andExpect(status().isOk())
				.andExpect(xpath("//*[@data-testid='following-count']").string("0"))
				.andExpect(xpath("//*[@data-testid='follower-count']").string("0"))
				.andExpect(xpath("//*[@data-testid='following-list']").doesNotExist())
				.andExpect(xpath("//*[@data-testid='follower-list']").doesNotExist())
				.andExpect(xpath("count(//section[@class='follow-section']/p[.='まだいません。'])").number(2.0));
	}

	@Test
	void databaseRejectsSelfFollowAndDuplicateFollow() {
		assertThatThrownBy(() -> jdbcTemplate.update(
				"INSERT INTO follows (follower_id, followed_id) VALUES (?, ?)", aliceId, aliceId))
				.isInstanceOf(DataIntegrityViolationException.class);

		jdbcTemplate.update("INSERT INTO follows (follower_id, followed_id) VALUES (?, ?)", bobId, aliceId);
		assertThatThrownBy(() -> jdbcTemplate.update(
				"INSERT INTO follows (follower_id, followed_id) VALUES (?, ?)", bobId, aliceId))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void deletingAUserRemovesTheirFollows() {
		jdbcTemplate.update("INSERT INTO follows (follower_id, followed_id) VALUES (?, ?)", bobId, aliceId);
		jdbcTemplate.update("INSERT INTO follows (follower_id, followed_id) VALUES (?, ?)", aliceId, bobId);

		jdbcTemplate.update("DELETE FROM users WHERE id = ?", bobId);

		assertThat(countAllFollows()).isZero();
	}

	private long createUser(String username) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES (?, ?, 'test-password-hash')
				RETURNING id
				""", Long.class, username, username);
	}

	private void createTrial(long authorId, String title, String createdAt) {
		jdbcTemplate.update("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category, created_at)
				VALUES (?, ?, 'situation', 'claim a', 'claim b', 'OTHER', CAST(? AS TIMESTAMPTZ))
				""", authorId, title, createdAt);
	}

	private int countFollows(long followerId, long followedId) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM follows WHERE follower_id = ? AND followed_id = ?",
				Integer.class, followerId, followedId);
	}

	private int countAllFollows() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM follows", Integer.class);
	}
}
