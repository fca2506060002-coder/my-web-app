package com.example.my_web_app.controller;

import java.util.Locale;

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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;

import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.xpath;

@SpringBootTest
@ActiveProfiles("test")
class AuthenticationAndSubmissionControllerTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_authentication_test");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private MockMvc mockMvc;

	@Autowired
	private PasswordEncoder passwordEncoder;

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
	void clearTestDatabase() {
		mockMvc = MockMvcBuilders.webAppContextSetup(applicationContext)
				.apply(springSecurity())
				.build();
		jdbcTemplate.execute("TRUNCATE TABLE votes, likes, trials, users RESTART IDENTITY CASCADE");
	}

	@Test
	void registrationAndLoginFormsArePublic() throws Exception {
		mockMvc.perform(get("/register").accept(MediaType.TEXT_HTML).with(anonymous()))
				.andExpect(status().isOk());
		mockMvc.perform(get("/login").accept(MediaType.TEXT_HTML).with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("ログイン")))
				.andExpect(content().string(org.hamcrest.Matchers.not(containsString("ログアウト"))));
	}

	@Test
	void registersValidAccountWithoutPersistingTheRawPassword() throws Exception {
		String password = "Passw0rd!";

		MvcResult registrationResult = mockMvc.perform(post("/register")
						.accept(MediaType.TEXT_HTML)
						.with(csrf())
						.param("username", "new-member")
						.param("password", password))
				.andExpect(status().is3xxRedirection())
				.andExpect(authenticated())
				.andReturn();

		String storedHash = jdbcTemplate.queryForObject(
				"SELECT password_hash FROM users WHERE username_normalized = ?",
				String.class, "new-member");
		assertThat(storedHash).isNotEqualTo(password);
		assertThat(passwordEncoder.matches(password, storedHash)).isTrue();

		MockHttpSession session = (MockHttpSession) registrationResult.getRequest().getSession(false);
		assertThat(session).isNotNull();
		mockMvc.perform(get("/trials/new").session(session).accept(MediaType.TEXT_HTML))
				.andExpect(status().isOk());
	}

	@Test
	void duplicateUsernameIsRejectedWithoutSavingAnotherAccount() throws Exception {
		createUser("existing-member", "Passw0rd!");

		mockMvc.perform(post("/register")
						.accept(MediaType.TEXT_HTML)
						.with(csrf())
						.param("username", " Existing-Member ")
						.param("password", "Another123!"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("このユーザー名は既に使われています。")));

		assertThat(countUsers()).isEqualTo(1);
	}

	@Test
	void registrationValidationShowsErrorsForEachInvalidFieldWithoutSaving() throws Exception {
		MvcResult result = mockMvc.perform(post("/register")
						.accept(MediaType.TEXT_HTML)
						.with(csrf())
						.param("username", " ")
						.param("password", "short7"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("ユーザー名")))
				.andExpect(content().string(containsString("パスワード")))
				.andReturn();

		assertThat(countUsers()).isZero();
		assertThat(result.getResponse().getContentAsString()).doesNotContain("short7");
	}

	@Test
	void anonymousTrialSubmissionIsRejectedWithoutSaving() throws Exception {
		mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.with(anonymous())
						.with(csrf())
						.param("title", "裁判タイトル")
						.param("situation", "状況")
						.param("claimA", "Aの主張")
						.param("category", "OTHER").param("claimB", "Bの主張"))
				.andExpect(status().is3xxRedirection());

		assertThat(countTrials()).isZero();
	}

	@Test
	void trialSubmissionValidationShowsFieldSpecificErrorsWithoutSaving() throws Exception {
		mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.with(user("validation-user"))
						.with(csrf())
						.param("title", " ")
						.param("situation", "")
						.param("claimA", "a".repeat(501))
						.param("category", "OTHER").param("claimB", "b".repeat(501)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("タイトル")))
				.andExpect(content().string(containsString("状況")))
				.andExpect(content().string(containsString("A側の主張")))
				.andExpect(content().string(containsString("B側の主張")));

		assertThat(countTrials()).isZero();
	}

	@Test
	void trialFormWarnsAgainstPostingPersonallyIdentifyingInformation() throws Exception {
		mockMvc.perform(get("/trials/new").accept(MediaType.TEXT_HTML).with(user("form-user")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("ログアウト")))
				.andExpect(content().string(containsString("name=\"_csrf\"")))
				.andExpect(content().string(containsString("action=\"/logout\"")))
				.andExpect(content().string(containsString(
						"実名・住所・電話番号・連絡先など、個人を特定できる情報を書かないでください")));
	}

	@Test
	void trialFormOffersFiveCategoriesUnselectedAndAcceptsCommentsByDefault() throws Exception {
		mockMvc.perform(get("/trials/new").accept(MediaType.TEXT_HTML).with(user("form-user")))
				.andExpect(status().isOk())
				.andExpect(xpath("count(//select[@id='category']/option[@value!=''])").number(5.0))
				.andExpect(xpath("//select[@id='category']/option[@value='CHEATING']").string("浮気"))
				.andExpect(xpath("//select[@id='category']/option[@selected]").doesNotExist())
				.andExpect(xpath("//input[@id='allowComments']/@checked").exists());
	}

	@Test
	void trialSubmissionWithoutCategoryShowsErrorKeepsInputAndDoesNotSave() throws Exception {
		mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.with(user("category-user"))
						.with(csrf())
						.param("title", "残しておくタイトル")
						.param("situation", "状況")
						.param("claimA", "Aの主張")
						.param("claimB", "Bの主張"))
				.andExpect(status().isOk())
				.andExpect(xpath("//p[@id='category-error']").string("カテゴリを選んでください"))
				.andExpect(xpath("//input[@id='title']/@value").string("残しておくタイトル"));

		assertThat(countTrials()).isZero();
	}

	@Test
	void trialSubmissionWithUnknownCategoryIsRejectedWithoutSaving() throws Exception {
		mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.with(user("category-user"))
						.with(csrf())
						.param("title", "タイトル")
						.param("situation", "状況")
						.param("claimA", "Aの主張")
						.param("claimB", "Bの主張")
						.param("category", "XXX"))
				.andExpect(status().isOk())
				.andExpect(xpath("//p[@id='category-error']").string("カテゴリを選んでください"));

		assertThat(countTrials()).isZero();
	}

	@Test
	void trialSubmissionSavesCategoryAndCommentSetting() throws Exception {
		long authorId = createUser("setting-author", "Passw0rd!");
		UserPrincipal author = new UserPrincipal(authorId, "setting-author", "setting-author", "unused");

		// An unchecked checkbox sends only Thymeleaf's hidden "_allowComments" marker.
		mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.with(user(author))
						.with(csrf())
						.param("title", "コメントなし")
						.param("situation", "状況")
						.param("claimA", "Aの主張")
						.param("claimB", "Bの主張")
						.param("category", "CHEATING")
						.param("_allowComments", "on"))
				.andExpect(status().is3xxRedirection());
		mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.with(user(author))
						.with(csrf())
						.param("title", "コメントあり")
						.param("situation", "状況")
						.param("claimA", "Aの主張")
						.param("claimB", "Bの主張")
						.param("category", "MONEY")
						.param("allowComments", "true")
						.param("_allowComments", "on"))
				.andExpect(status().is3xxRedirection());

		assertThat(jdbcTemplate.queryForList(
				"SELECT title || ':' || category || ':' || allow_comments FROM trials ORDER BY id",
				String.class))
				.containsExactly("コメントなし:CHEATING:false", "コメントあり:MONEY:true");
	}

	@Test
	void trialSubmissionUsesAuthenticatedPrincipalIdInsteadOfRequestParameter() throws Exception {
		String username = "trial-author";
		String password = "Passw0rd!";
		long authorId = createUser(username, password);
		long spoofedAuthorId = createUser("other-user", "OtherPass123!");

		MvcResult loginResult = mockMvc.perform(post("/login")
						.accept(MediaType.TEXT_HTML)
						.with(csrf())
						.param("username", username)
						.param("password", password))
				.andExpect(status().is3xxRedirection())
				.andExpect(authenticated())
				.andReturn();
		MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertThat(session).isNotNull();

		MvcResult submissionResult = mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.session(session)
						.with(csrf())
						.param("title", "投稿者IDの検証")
						.param("situation", "状況")
						.param("claimA", "Aの主張")
						.param("category", "OTHER").param("claimB", "Bの主張")
						.param("authorId", Long.toString(spoofedAuthorId)))
				.andExpect(status().is3xxRedirection())
				.andReturn();

		String redirectUrl = submissionResult.getResponse().getRedirectedUrl();
		assertThat(redirectUrl).startsWith("/trials/");
		long trialId = Long.parseLong(redirectUrl.substring("/trials/".length()));
		assertThat(jdbcTemplate.queryForObject(
				"SELECT author_id FROM trials WHERE id = ?", Long.class, trialId))
				.isEqualTo(authorId);
		assertThat(countTrials()).isEqualTo(1);
	}

	@Test
	void successfulLoginCanBeLoggedOutAndTheSessionIsInvalidated() throws Exception {
		String username = "login-user";
		String password = "Passw0rd!";
		createUser(username, password);

		MvcResult loginResult = mockMvc.perform(post("/login")
						.accept(MediaType.TEXT_HTML)
						.with(csrf())
						.param("username", username)
						.param("password", password))
				.andExpect(status().is3xxRedirection())
				.andExpect(authenticated())
				.andReturn();
		MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertThat(session).isNotNull();

		mockMvc.perform(post("/logout")
						.accept(MediaType.TEXT_HTML)
						.session(session)
						.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(unauthenticated());

		assertThat(session.isInvalid()).isTrue();
		mockMvc.perform(get("/trials/new").accept(MediaType.TEXT_HTML).session(session))
				.andExpect(status().is3xxRedirection());
	}

	@Test
	void logoutPostWithoutCsrfTokenIsRejected() throws Exception {
		mockMvc.perform(post("/logout").with(user("logout-user")))
				.andExpect(status().isForbidden());
	}

	@Test
	void failedLoginDoesNotRevealWhetherUsernameExists() throws Exception {
		createUser("existing-user", "Correct123!");

		MvcResult wrongPassword = mockMvc.perform(post("/login")
						.accept(MediaType.TEXT_HTML)
						.with(csrf())
						.param("username", "existing-user")
						.param("password", "Wrong123!"))
				.andReturn();
		MvcResult unknownUsername = mockMvc.perform(post("/login")
						.accept(MediaType.TEXT_HTML)
						.with(csrf())
						.param("username", "unknown-user")
						.param("password", "Wrong123!"))
				.andReturn();

		assertThat(wrongPassword.getResponse().getStatus())
				.isEqualTo(unknownUsername.getResponse().getStatus());
		assertThat(wrongPassword.getResponse().getRedirectedUrl())
				.isEqualTo(unknownUsername.getResponse().getRedirectedUrl());
		assertThat(wrongPassword.getResponse().getContentAsString())
				.isEqualTo(unknownUsername.getResponse().getContentAsString());

		mockMvc.perform(get("/login")
						.accept(MediaType.TEXT_HTML)
						.param("error", ""))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(
						"ユーザー名またはパスワードが正しくありません。")));
	}

	private long createUser(String username, String password) {
		String normalizedUsername = username.strip().toLowerCase(Locale.ROOT);
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES (?, ?, ?)
				RETURNING id
				""", Long.class, username, normalizedUsername, passwordEncoder.encode(password));
	}

	private int countUsers() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
	}

	private int countTrials() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM trials", Integer.class);
	}
}
