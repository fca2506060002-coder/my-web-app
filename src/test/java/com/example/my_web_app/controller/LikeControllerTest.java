package com.example.my_web_app.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import com.example.my_web_app.service.LikeService;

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
class LikeControllerTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_like_controller_test");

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
	private LikeService likeService;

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

		authorId = createUser("like-author");
		voterId = createUser("like-voter");
		author = new UserPrincipal(authorId, "like-author", "like-author", "test-password-hash");
		voter = new UserPrincipal(voterId, "like-voter", "like-voter", "test-password-hash");
		trialId = createTrial(authorId);
	}

	@Test
	void rejectsAnonymousPostWithoutCallingService() throws Exception {
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(anonymous())
						.with(csrf())
						.param("liked", "true"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));

		verifyNoInteractions(likeService);
		assertThat(countLikes()).isZero();
	}

	@Test
	void rejectsPostWithoutCsrfToken() throws Exception {
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.param("liked", "true"))
				.andExpect(status().isForbidden());

		verifyNoInteractions(likeService);
		assertThat(countLikes()).isZero();
	}

	@Test
	void acceptsLikeAndRedirectsToDetail() throws Exception {
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.with(csrf())
						.param("liked", "true"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/trials/" + trialId));

		verify(likeService).setLiked(voterId, trialId, true);
	}

	@Test
	void acceptsRemoveAndRedirectsToDetail() throws Exception {
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.with(csrf())
						.param("liked", "false"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/trials/" + trialId));

		verify(likeService).setLiked(voterId, trialId, false);
	}

	@Test
	void acceptsLikeFromHomeAndRedirectsBackToHome() throws Exception {
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.with(csrf())
						.param("liked", "true")
						.param("returnTo", "/?focus=like-" + trialId))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/?focus=like-" + trialId));

		verify(likeService).setLiked(voterId, trialId, true);
	}

	@Test
	void ignoresExternalReturnToAndRedirectsToDetail() throws Exception {
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.with(csrf())
						.param("liked", "true")
						.param("returnTo", "//evil.example/"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/trials/" + trialId));
	}

	@Test
	void returnsJsonForAsyncLikeWithoutRedirect() throws Exception {
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.with(user(voter))
						.with(csrf())
						.header("X-Requested-With", "XMLHttpRequest")
						.param("liked", "true")
						.param("returnTo", "/?focus=like-" + trialId))
				.andExpect(status().isOk())
				.andExpect(content().json("{\"liked\":true}"));

		verify(likeService).setLiked(voterId, trialId, true);
	}

	@Test
	void rejectsAuthorOperation() throws Exception {
		doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
				.when(likeService).setLiked(authorId, trialId, true);

		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(author))
						.with(csrf())
						.param("liked", "true"))
				.andExpect(status().isForbidden())
				.andExpect(content().string(org.hamcrest.Matchers.containsString(
						"この操作を行う権限がありません。")));

		verify(likeService).setLiked(authorId, trialId, true);
		assertThat(countLikes()).isZero();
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

	private int countLikes() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM likes", Integer.class);
	}
}
