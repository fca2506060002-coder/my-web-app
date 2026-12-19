package com.example.my_web_app.controller;

import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;

import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.VotingService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class VotingControllerTest {

	private static final long SPOOFED_USER_ID = 999L;
	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_voting_controller_test");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private WebApplicationContext applicationContext;

	private MockMvc mockMvc;
	private UserPrincipal author;
	private UserPrincipal voter;
	private long authorId;
	private long voterId;
	private long trialId;

	@MockitoBean
	private VotingService votingService;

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
		assertThat(applicationContext.getBeansOfType(VotingController.class)).hasSize(1);
		jdbcTemplate.execute("TRUNCATE TABLE votes, likes, trials, users RESTART IDENTITY CASCADE");

		authorId = createUser("test-author");
		voterId = createUser("test-voter");
		author = new UserPrincipal(authorId, "test-author", "test-author", "test-password-hash");
		voter = new UserPrincipal(voterId, "test-voter", "test-voter", "test-password-hash");
		trialId = createTrial(authorId);
	}

	@Test
	void redirectsAnonymousHtmlVotePostToLoginWithoutCallingService() throws Exception {
		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(anonymous())
						.with(csrf())
						.param("choice", "A_BAD"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));

		verifyNoInteractions(votingService);
		assertThat(countVotes()).isZero();
	}

	@Test
	void rejectsAuthenticatedVotePostWithoutCsrfToken() throws Exception {
		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.param("choice", "A_BAD"))
				.andExpect(status().isForbidden());

		verifyNoInteractions(votingService);
		assertThat(countVotes()).isZero();
	}

	@ParameterizedTest
	@MethodSource("validChoices")
	void acceptsEachChoiceAndRedirectsToTrialResults(String choice) throws Exception {
		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.with(csrf())
						.param("choice", choice))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/trials/" + trialId + "/results"));

		verify(votingService).vote(voterId, trialId, choice);
	}

	private static Stream<Arguments> validChoices() {
		return Stream.of("A_BAD", "B_BAD", "NEITHER").map(Arguments::of);
	}

	@Test
	void usesAuthenticatedUserIdInsteadOfSpoofedRequestParameters() throws Exception {
		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.with(csrf())
						.param("choice", "B_BAD")
						.param("userId", Long.toString(SPOOFED_USER_ID))
						.param("voterId", Long.toString(SPOOFED_USER_ID)))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/trials/" + trialId + "/results"));

		verify(votingService).vote(voterId, trialId, "B_BAD");
	}

	@Test
	void rejectsInvalidChoiceWithoutRecordingAVote() throws Exception {
		doThrow(new IllegalArgumentException("Invalid choice."))
				.when(votingService).vote(voterId, trialId, "INVALID");

		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.with(csrf())
						.param("choice", "INVALID"))
				.andExpect(status().isBadRequest());

		verify(votingService).vote(voterId, trialId, "INVALID");
		assertThat(countVotes()).isZero();
	}

	@Test
	void rendersExistingForbiddenErrorWhenAuthorAttemptsToVote() throws Exception {
		doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
				.when(votingService).vote(authorId, trialId, "A_BAD");

		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(author))
						.with(csrf())
						.param("choice", "A_BAD"))
				.andExpect(status().isForbidden())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"この操作を行う権限がありません。")));

		verify(votingService).vote(authorId, trialId, "A_BAD");
		assertThat(countVotes()).isZero();
	}

	@Test
	void returnsNotFoundWhenVotingForUnknownTrial() throws Exception {
		doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND))
				.when(votingService).vote(voterId, Long.MAX_VALUE, "A_BAD");

		mockMvc.perform(post("/trials/{id}/vote", Long.MAX_VALUE)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.with(csrf())
						.param("choice", "A_BAD"))
				.andExpect(status().isNotFound());

		verify(votingService).vote(voterId, Long.MAX_VALUE, "A_BAD");
		assertThat(countVotes()).isZero();
	}

	private long createUser(String username) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES (?, ?, 'test-password-hash')
				RETURNING id
				""", Long.class, username, username);
	}

	private long createTrial(long authorId) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category)
				VALUES (?, 'title', 'situation', 'claim a', 'claim b', 'OTHER')
				RETURNING id
				""", Long.class, authorId);
	}

	private int countVotes() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM votes", Integer.class);
	}
}
