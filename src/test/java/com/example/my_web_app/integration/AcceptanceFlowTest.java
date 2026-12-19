package com.example.my_web_app.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class AcceptanceFlowTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_acceptance_flow_test");
	private static final String AUTHOR_USERNAME = "a".repeat(30);
	private static final String AUTHOR_PASSWORD = "Pass123!";
	private static final String TRIAL_TITLE = "T".repeat(100);

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private WebApplicationContext applicationContext;

	private MockMvc mockMvc;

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
		jdbcTemplate.execute("TRUNCATE TABLE votes, likes, trials, users RESTART IDENTITY CASCADE");
	}

	@Test
	void completesRegistrationSubmissionVotingLikingAndDeletionFlow() throws Exception {
		MockHttpSession authorSession = register(AUTHOR_USERNAME, AUTHOR_PASSWORD);
		String passwordHash = jdbcTemplate.queryForObject(
				"SELECT password_hash FROM users WHERE username_normalized = ?",
				String.class,
				AUTHOR_USERNAME);
		assertThat(passwordHash).isNotEqualTo(AUTHOR_PASSWORD);
		assertThat(passwordEncoder.matches(AUTHOR_PASSWORD, passwordHash)).isTrue();
		assertThat(count("users")).isEqualTo(1);

		rejectRegistrationOutsideUsernameBoundary();

		MvcResult submission = mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.session(authorSession)
						.with(csrf())
						.param("title", TRIAL_TITLE)
						.param("situation", "S".repeat(1000))
						.param("claimA", "A".repeat(500))
						.param("category", "OTHER").param("claimB", "B".repeat(500)))
				.andExpect(status().is3xxRedirection())
				.andReturn();
		long trialId = trialIdFromRedirect(submission);
		assertThat(count("trials")).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT author_id FROM trials WHERE id = ?", Long.class, trialId))
				.isEqualTo(userId(AUTHOR_USERNAME));

		rejectSubmissionOutsideTextBoundary(authorSession);
		assertThat(count("trials")).isEqualTo(1);

		mockMvc.perform(get("/trials/{id}", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(TRIAL_TITLE)))
				// Spec 002 (FR-011) replaced anonymous authors: the detail page names and links the author.
				.andExpect(content().string(containsString(AUTHOR_USERNAME)))
				.andExpect(content().string(containsString("/users/" + userId(AUTHOR_USERNAME))));
		mockMvc.perform(get("/trials/{id}/results", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("まだ投票がありません")));

		MockHttpSession voterSession = register("voter", "Voter123!");

		rejectAnonymousSubmissionWithoutDatabaseChanges();
		rejectAuthorVotingAndLiking(trialId, authorSession);
		assertThat(countByTrial("votes", trialId)).isZero();
		assertThat(countByTrial("likes", trialId)).isZero();

		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.session(voterSession)
						.param("choice", "A_BAD"))
				.andExpect(status().isForbidden());
		assertThat(countByTrial("votes", trialId)).isZero();

		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.session(voterSession)
						.with(csrf())
						.param("choice", "INVALID"))
				.andExpect(status().isBadRequest());
		assertThat(countByTrial("votes", trialId)).isZero();

		vote(voterSession, trialId, "A_BAD");
		vote(voterSession, trialId, "B_BAD");
		assertThat(countByTrial("votes", trialId)).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT choice FROM votes WHERE trial_id = ?", String.class, trialId))
				.isEqualTo("B_BAD");
		mockMvc.perform(get("/trials/{id}/results", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Bが悪い:")))
				.andExpect(content().string(containsString("投票総数:")));

		setLiked(voterSession, trialId, true);
		assertThat(countByTrial("likes", trialId)).isEqualTo(1);
		setLiked(voterSession, trialId, false);
		assertThat(countByTrial("likes", trialId)).isZero();
		setLiked(voterSession, trialId, true);
		assertThat(countByTrial("likes", trialId)).isEqualTo(1);

		mockMvc.perform(post("/trials/{id}/delete", trialId)
						.accept(MediaType.TEXT_HTML)
						.session(voterSession)
						.with(csrf()))
				.andExpect(status().isForbidden());
		assertThat(count("trials")).isEqualTo(1);
		assertThat(countByTrial("votes", trialId)).isEqualTo(1);
		assertThat(countByTrial("likes", trialId)).isEqualTo(1);

		mockMvc.perform(post("/trials/{id}/delete", trialId)
						.accept(MediaType.TEXT_HTML)
						.session(authorSession)
						.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/me"));

		assertThat(count("trials")).isZero();
		assertThat(countByTrial("votes", trialId)).isZero();
		assertThat(countByTrial("likes", trialId)).isZero();
		mockMvc.perform(get("/trials/{id}", trialId).accept(MediaType.TEXT_HTML))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/trials/{id}/results", trialId).accept(MediaType.TEXT_HTML))
				.andExpect(status().isNotFound());
	}

	private MockHttpSession register(String username, String password) throws Exception {
		MvcResult result = mockMvc.perform(post("/register")
						.accept(MediaType.TEXT_HTML)
						.with(csrf())
						.param("username", username)
						.param("password", password))
				.andExpect(status().is3xxRedirection())
				.andReturn();
		MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
		assertThat(session).isNotNull();
		return session;
	}

	private void rejectRegistrationOutsideUsernameBoundary() throws Exception {
		mockMvc.perform(post("/register")
						.accept(MediaType.TEXT_HTML)
						.with(csrf())
						.param("username", "u".repeat(31))
						.param("password", "Pass123!"))
				.andExpect(status().isOk());
		assertThat(count("users")).isEqualTo(1);
	}

	private void rejectSubmissionOutsideTextBoundary(MockHttpSession authorSession) throws Exception {
		mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.session(authorSession)
						.with(csrf())
						.param("title", "T".repeat(101))
						.param("situation", "situation")
						.param("claimA", "claim A")
						.param("category", "OTHER").param("claimB", "claim B"))
				.andExpect(status().isOk());
	}

	private void rejectAnonymousSubmissionWithoutDatabaseChanges() throws Exception {
		mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.with(anonymous())
						.with(csrf())
						.param("title", "anonymous post")
						.param("situation", "situation")
						.param("claimA", "claim A")
						.param("category", "OTHER").param("claimB", "claim B"))
				.andExpect(status().is3xxRedirection());
		assertThat(count("trials")).isEqualTo(1);
	}

	private void rejectAuthorVotingAndLiking(long trialId, MockHttpSession authorSession) throws Exception {
		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.session(authorSession)
						.with(csrf())
						.param("choice", "A_BAD"))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.session(authorSession)
						.with(csrf())
						.param("liked", "true"))
				.andExpect(status().isForbidden());
	}

	private void vote(MockHttpSession session, long trialId, String choice) throws Exception {
		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.session(session)
						.with(csrf())
						.param("choice", choice))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/trials/" + trialId + "/results"));
	}

	private void setLiked(MockHttpSession session, long trialId, boolean liked) throws Exception {
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.session(session)
						.with(csrf())
						.param("liked", Boolean.toString(liked)))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/trials/" + trialId));
	}

	private long userId(String username) {
		return jdbcTemplate.queryForObject(
				"SELECT id FROM users WHERE username_normalized = ?",
				Long.class,
				username.toLowerCase(java.util.Locale.ROOT));
	}

	private long trialIdFromRedirect(MvcResult result) {
		String redirectUrl = result.getResponse().getRedirectedUrl();
		assertThat(redirectUrl).startsWith("/trials/");
		return Long.parseLong(redirectUrl.substring("/trials/".length()));
	}

	private int count(String table) {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
	}

	private int countByTrial(String table, long trialId) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM " + table + " WHERE trial_id = ?",
				Integer.class,
				trialId);
	}
}
