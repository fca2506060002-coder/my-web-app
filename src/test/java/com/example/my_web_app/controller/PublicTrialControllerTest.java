package com.example.my_web_app.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;

import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.xpath;

@SpringBootTest
@ActiveProfiles("test")
class PublicTrialControllerTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_public_controller_test");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private MockMvc mockMvc;

	@Autowired
	private WebApplicationContext applicationContext;

	@DynamicPropertySource
	static void registerPostgresProperties(DynamicPropertyRegistry registry) {
		POSTGRES.start();
		registry.add("testcontainers.postgresql.jdbc-url", POSTGRES::getJdbcUrl);
		registry.add("testcontainers.postgresql.username", POSTGRES::getUsername);
		registry.add("testcontainers.postgresql.password", POSTGRES::getPassword);
	}

	@BeforeEach
	void clearTables() {
		mockMvc = MockMvcBuilders.webAppContextSetup(applicationContext)
				.apply(springSecurity())
				.build();
		jdbcTemplate.execute("TRUNCATE TABLE votes, likes, trials, users RESTART IDENTITY CASCADE");
	}

	@Test
	void anonymousVisitorCanViewHomeTrialListWithoutAuthorUsernames() throws Exception {
		long authorId = createUser("home-private-author");
		createTrial(authorId, "HOMEで公開する裁判", "HOME用の状況", "Aの主張", "Bの主張");
		createTrial(authorId, "もう一件の公開裁判", "二件目の状況", "二件目のAの主張", "二件目のBの主張");

		mockMvc.perform(get("/").with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(unauthenticated())
				.andExpect(content().string(containsString("HOMEで公開する裁判")))
				.andExpect(content().string(containsString("もう一件の公開裁判")))
				.andExpect(content().string(not(containsString("home-private-author"))));
	}

	@Test
	void anonymousVisitorCanLoadApplicationStylesheet() throws Exception {
		mockMvc.perform(get("/css/application.css").with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(unauthenticated());
	}

	@Test
	void anonymousVisitorCanLoadHomeScript() throws Exception {
		mockMvc.perform(get("/js/home.js").with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(unauthenticated());
	}

	@Test
	void anonymousVisitorCanViewTrialDetailsWithoutAuthorUsername() throws Exception {
		long authorId = createUser("detail-private-author");
		long trialId = createTrial(
				authorId, "裁判詳細のタイトル", "裁判詳細の状況説明", "A側の具体的な主張", "B側の具体的な主張");

		mockMvc.perform(get("/trials/{id}", trialId).with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(unauthenticated())
				.andExpect(content().string(containsString("裁判詳細のタイトル")))
				.andExpect(content().string(containsString("裁判詳細の状況説明")))
				.andExpect(content().string(containsString("A側の具体的な主張")))
				.andExpect(content().string(containsString("B側の具体的な主張")))
				.andExpect(xpath("//*[@data-testid='vote-form']").doesNotExist())
				.andExpect(xpath("//*[@data-testid='vote-results-link']/@href")
						.string("/trials/" + trialId + "/results"))
				.andExpect(content().string(not(containsString("detail-private-author"))));
	}

	@Test
	void authenticatedNonAuthorCanVoteAndSeeTheResultsLink() throws Exception {
		long authorId = createUser("detail-author");
		long voterId = createUser("detail-voter");
		long trialId = createTrial(authorId, "投票できる裁判", "状況", "Aの主張", "Bの主張");
		UserPrincipal voter = new UserPrincipal(
				voterId, "detail-voter", "detail-voter", "test-password-hash");

		mockMvc.perform(get("/trials/{id}", trialId).with(user(voter)))
				.andExpect(status().isOk())
				.andExpect(xpath("//*[@data-testid='vote-form']").exists())
				.andExpect(xpath("//*[@data-testid='vote-form']//input[@name='choice']").nodeCount(3))
				.andExpect(xpath("//*[@data-testid='vote-form']//input[@name='_csrf']").exists())
				.andExpect(xpath("//*[@data-testid='vote-results-link']/@href")
						.string("/trials/" + trialId + "/results"))
				.andExpect(content().string(containsString("Aが悪い")))
				.andExpect(content().string(containsString("Bが悪い")))
				.andExpect(content().string(containsString("どちらも悪くない")));
	}

	@Test
	void newlyRegisteredUserSeesVoteFormForAnotherUsersTrial() throws Exception {
		long authorId = createUser("registered-detail-author");
		long trialId = createTrial(authorId, "別ユーザーの裁判", "状況", "Aの主張", "Bの主張");

		var registration = mockMvc.perform(post("/register")
						.with(csrf())
						.param("username", "registered-detail-voter")
						.param("password", "Passw0rd!"))
				.andExpect(status().is3xxRedirection())
				.andExpect(authenticated())
				.andReturn();
		MockHttpSession session = (MockHttpSession) registration.getRequest().getSession(false);
		assertThat(session).isNotNull();
		long voterId = jdbcTemplate.queryForObject(
				"SELECT id FROM users WHERE username_normalized = ?",
				Long.class,
				"registered-detail-voter");
		assertThat(voterId).isNotEqualTo(authorId);

		mockMvc.perform(get("/trials/{id}", trialId).session(session))
				.andExpect(status().isOk())
				.andExpect(xpath("//*[@data-testid='vote-form']").exists())
				.andExpect(xpath("//*[@data-testid='vote-form']//input[@name='choice']").nodeCount(3))
				.andExpect(xpath("//*[@data-testid='vote-results-link']/@href")
						.string("/trials/" + trialId + "/results"));
	}

	@Test
	void trialAuthorDoesNotSeeVoteFormAndCanSeeTheResultsLink() throws Exception {
		long authorId = createUser("detail-own-author");
		long trialId = createTrial(authorId, "自分の裁判", "状況", "Aの主張", "Bの主張");
		UserPrincipal author = new UserPrincipal(
				authorId, "detail-own-author", "detail-own-author", "test-password-hash");

		mockMvc.perform(get("/trials/{id}", trialId).with(user(author)))
				.andExpect(status().isOk())
				.andExpect(xpath("//*[@data-testid='vote-form']").doesNotExist())
				.andExpect(xpath("//*[@data-testid='vote-results-link']/@href")
						.string("/trials/" + trialId + "/results"))
				.andExpect(content().string(containsString("あなたの裁判です。投票はできません。")));
	}

	@Test
	void anonymousVisitorCanViewNoVoteResultMessage() throws Exception {
		long authorId = createUser("zero-vote-private-author");
		long trialId = createTrial(
				authorId, "投票前の裁判", "投票前の状況", "投票前のAの主張", "投票前のBの主張");

		mockMvc.perform(get("/trials/{id}/results", trialId).with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(unauthenticated())
				.andExpect(content().string(containsString("まだ投票がありません")))
				.andExpect(xpath("//*[@data-testid='vote-results-chart']").doesNotExist())
				.andExpect(content().string(not(containsString("zero-vote-private-author"))));
	}

	@Test
	void anonymousVisitorCanViewVoteCountsAndRoundedPercentagesForAllChoices() throws Exception {
		long authorId = createUser("voted-private-author");
		long trialId = createTrial(
				authorId, "投票済みの裁判", "投票済みの状況", "投票済みのAの主張", "投票済みのBの主張");
		insertVotes(trialId, 3, 2, 2);

		mockMvc.perform(get("/trials/{id}/results", trialId).with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(unauthenticated())
				.andExpect(xpath("//*[@data-vote-choice='A_BAD']").string(allOf(
						containsString("Aが悪い"), containsString("3票"), containsString("43%"))))
				.andExpect(xpath("//*[@data-vote-choice='B_BAD']").string(allOf(
						containsString("Bが悪い"), containsString("2票"), containsString("29%"))))
				.andExpect(xpath("//*[@data-vote-choice='NEITHER']").string(allOf(
						containsString("どちらも悪くない"), containsString("2票"), containsString("29%"))))
				.andExpect(xpath("//*[@data-testid='vote-results-chart']").exists())
				.andExpect(content().string(not(containsString("voted-private-author"))));
	}

	private long createUser(String username) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES (?, ?, 'test-hash')
				RETURNING id
				""", Long.class, username, username);
	}

	private long createTrial(long authorId, String title, String situation, String claimA, String claimB) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b)
				VALUES (?, ?, ?, ?, ?)
				RETURNING id
				""", Long.class, authorId, title, situation, claimA, claimB);
	}

	private void insertVotes(long trialId, int aBadVotes, int bBadVotes, int neitherVotes) {
		insertVotesForChoice(trialId, "A_BAD", aBadVotes, "a-voter-");
		insertVotesForChoice(trialId, "B_BAD", bBadVotes, "b-voter-");
		insertVotesForChoice(trialId, "NEITHER", neitherVotes, "neither-voter-");
	}

	private void insertVotesForChoice(long trialId, String choice, int count, String usernamePrefix) {
		for (int index = 0; index < count; index++) {
			long voterId = createUser(usernamePrefix + index);
			jdbcTemplate.update(
					"INSERT INTO votes (user_id, trial_id, choice) VALUES (?, ?, ?)",
					voterId, trialId, choice);
		}
	}
}
