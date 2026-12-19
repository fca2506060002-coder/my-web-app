package com.example.my_web_app.controller;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;

import com.example.my_web_app.model.MyPage;
import com.example.my_web_app.model.TrialCategory;
import com.example.my_web_app.model.TrialSummary;
import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.MyPageService;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class MyPageControllerTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_my_page_controller_test");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private WebApplicationContext applicationContext;

	@MockitoBean
	private MyPageService myPageService;

	private MockMvc mockMvc;
	private UserPrincipal userPrincipal;
	private long userId;
	private long trialId;
	private long otherTrialId;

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
		userId = jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES ('current-user', 'current-user', 'test-password-hash')
				RETURNING id
				""", Long.class);
		trialId = jdbcTemplate.queryForObject("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category)
				VALUES (?, 'my trial', 'situation', 'claim a', 'claim b', 'OTHER')
				RETURNING id
				""", Long.class, userId);
		long otherUserId = jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES ('other-user', 'other-user', 'test-password-hash')
				RETURNING id
				""", Long.class);
		otherTrialId = jdbcTemplate.queryForObject("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category)
				VALUES (?, 'not my trial', 'situation', 'claim a', 'claim b', 'OTHER')
				RETURNING id
				""", Long.class, otherUserId);
		userPrincipal = new UserPrincipal(
				userId, "current-user", "current-user", "test-password-hash");
	}

	@Test
	void redirectsAnonymousVisitorToLogin() throws Exception {
		mockMvc.perform(get("/me")
						.accept(MediaType.TEXT_HTML)
						.with(anonymous()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));

		verifyNoInteractions(myPageService);
	}

	@Test
	void displaysAuthenticatedUsernameOnlyOwnTrialsAndDetailLink() throws Exception {
		TrialSummary trial = new TrialSummary(
				trialId,
				"my trial",
				OffsetDateTime.parse("2026-11-28T10:00:00Z"),
				0,
				userId,
				"current-user",
				TrialCategory.OTHER);
		when(myPageService.getMyPage(userId))
				.thenReturn(new MyPage("current-user", List.of(trial), List.of(), List.of()));

		mockMvc.perform(get("/me")
						.accept(MediaType.TEXT_HTML)
						.with(user(userPrincipal)))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("current-user")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("my trial")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("/trials/" + trialId)))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("not my trial"))));

		verify(myPageService).getMyPage(userId);
	}

	@Test
	void rejectsDeletingAnotherUsersTrial() throws Exception {
		doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN))
				.when(myPageService).deleteTrial(userId, otherTrialId);

		mockMvc.perform(post("/trials/{id}/delete", otherTrialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(userPrincipal))
						.with(csrf())
						.param("trialId", Long.toString(otherTrialId))
						.param("authorId", Long.toString(Long.MAX_VALUE)))
				.andExpect(status().isForbidden())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"この操作を行う権限がありません。")));

		verify(myPageService).deleteTrial(userId, otherTrialId);
	}

	@Test
	void redirectsToMyPageAfterDeletingOwnTrial() throws Exception {
		mockMvc.perform(post("/trials/{id}/delete", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(userPrincipal))
						.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/me"));

		verify(myPageService).deleteTrial(userId, trialId);
	}
}
