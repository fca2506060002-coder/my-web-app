package com.example.my_web_app.security;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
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

import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WebSecurityRegressionTest {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_web_security_test");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private WebApplicationContext applicationContext;

	@LocalServerPort
	private int port;

	private MockMvc mockMvc;
	private long authorId;
	private long voterId;
	private long trialId;
	private UserPrincipal author;
	private UserPrincipal voter;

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

		authorId = createUser("security-author", "Author123!");
		voterId = createUser("security-voter", "Voter123!");
		author = principal(authorId, "security-author", "Author123!");
		voter = principal(voterId, "security-voter", "Voter123!");
		trialId = createTrial(authorId, "ordinary title", "ordinary situation");
	}

	@Test
	void requiresCsrfForStateChangesAndRejectsAnonymousOperationsWithoutSideEffects() throws Exception {
		mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.with(anonymous())
						.with(csrf())
						.param("title", "anonymous post")
						.param("situation", "situation")
						.param("claimA", "A claim")
						.param("category", "OTHER").param("claimB", "B claim"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));
		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(anonymous())
						.with(csrf())
						.param("choice", "A_BAD"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(anonymous())
						.with(csrf())
						.param("liked", "true"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));
		mockMvc.perform(post("/trials/{id}/delete", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(anonymous())
						.with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));

		mockMvc.perform(post("/trials/{id}/vote", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.param("choice", "A_BAD"))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/trials/{id}/like", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(voter))
						.param("liked", "true"))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/trials/{id}/delete", trialId)
						.accept(MediaType.TEXT_HTML)
						.with(user(author)))
				.andExpect(status().isForbidden());

		assertThat(count("trials")).isEqualTo(1);
		assertThat(countByTrial("votes")).isZero();
		assertThat(countByTrial("likes")).isZero();
	}

	@Test
	void storesAuthenticationInSessionAndLogoutExpiresSessionCookie() throws Exception {
		String baseUrl = "http://localhost:" + port;

		HttpResponseData registerPage = sendHttp(baseUrl, "/register", "GET", null, null);
		assertThat(registerPage.status()).isEqualTo(200);
		String sessionCookie = sessionCookie(null, registerPage.setCookie());
		assertThat(sessionCookie).startsWith("JSESSIONID=");

		HttpResponseData registration = sendHttp(
				baseUrl,
				"/register",
				"POST",
				sessionCookie,
				formBody(
						"username", "session-user",
						"password", "Session123!",
						"_csrf", csrfToken(registerPage.body())));
		assertThat(registration.status()).isEqualTo(302);
		sessionCookie = sessionCookie(sessionCookie, registration.setCookie());

		HttpResponseData myPage = sendHttp(baseUrl, "/me", "GET", sessionCookie, null);
		assertThat(myPage.status()).isEqualTo(200);
		assertThat(myPage.body()).contains("session-user");
		String logoutCsrf = csrfToken(myPage.body());

		HttpResponseData logout = sendHttp(
				baseUrl,
				"/logout",
				"POST",
				sessionCookie,
				formBody("_csrf", logoutCsrf));
		assertThat(logout.status()).isEqualTo(302);
		assertThat(logout.setCookie()).contains("JSESSIONID=;").contains("Expires=");
		sessionCookie = sessionCookie(sessionCookie, logout.setCookie());
		assertThat(sessionCookie).isNull();

		HttpResponseData afterLogout = sendHttp(baseUrl, "/me", "GET", sessionCookie, null);
		assertThat(afterLogout.status()).isEqualTo(302);
		assertThat(afterLogout.location()).contains("/login");
	}

	@Test
	void keepsPasswordsPrivateAndEscapesUserSuppliedHtmlOnPublicPages() throws Exception {
		String password = "Escape123!";
		MockHttpSession session = register("escaped-author", password);
		String storedHash = jdbcTemplate.queryForObject(
				"SELECT password_hash FROM users WHERE username_normalized = ?",
				String.class,
				"escaped-author");
		assertThat(storedHash).isNotEqualTo(password);
		assertThat(passwordEncoder.matches(password, storedHash)).isTrue();

		String dangerousTitle = "<script>alert('x')</script>";
		MvcResult submitted = mockMvc.perform(post("/trials")
						.accept(MediaType.TEXT_HTML)
						.session(session)
						.with(csrf())
						.param("title", dangerousTitle)
						.param("situation", "situation")
						.param("claimA", "A claim")
						.param("category", "OTHER").param("claimB", "B claim"))
				.andExpect(status().is3xxRedirection())
				.andReturn();
		long submittedTrialId = trialIdFromRedirect(submitted);

		// Spec 002 (FR-011) shows author names publicly; the password must still never appear.
		mockMvc.perform(get("/").accept(MediaType.TEXT_HTML).with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("escaped-author")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						containsString(password))));
		mockMvc.perform(get("/trials/{id}", submittedTrialId)
						.accept(MediaType.TEXT_HTML)
						.with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("&lt;script&gt;")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						containsString("<script>"))))
				.andExpect(content().string(containsString("escaped-author")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						containsString(password))));
		mockMvc.perform(get("/trials/{id}/results", submittedTrialId)
						.accept(MediaType.TEXT_HTML)
						.with(anonymous()))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.not(
						containsString("escaped-author"))));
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

	private String csrfToken(String html) {
		Matcher matcher = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(html);
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

	private String formBody(String... keyValues) {
		StringBuilder body = new StringBuilder();
		for (int index = 0; index < keyValues.length; index += 2) {
			if (body.length() > 0) {
				body.append('&');
			}
			body.append(URLEncoder.encode(keyValues[index], StandardCharsets.UTF_8))
					.append('=')
					.append(URLEncoder.encode(keyValues[index + 1], StandardCharsets.UTF_8));
		}
		return body.toString();
	}

	private HttpResponseData sendHttp(
			String baseUrl,
			String path,
			String method,
			String sessionCookie,
			String formBody) throws IOException {
		HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
		connection.setRequestMethod(method);
		connection.setInstanceFollowRedirects(false);
		connection.setRequestProperty("Accept", "text/html");
		if (sessionCookie != null) {
			connection.setRequestProperty("Cookie", sessionCookie);
		}
		if (formBody != null) {
			connection.setDoOutput(true);
			connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
			connection.getOutputStream().write(formBody.getBytes(StandardCharsets.UTF_8));
		}

		int statusCode = connection.getResponseCode();
		InputStream responseStream = statusCode >= 400
				? connection.getErrorStream()
				: connection.getInputStream();
		String responseBody = responseStream == null
				? ""
				: new String(responseStream.readAllBytes(), StandardCharsets.UTF_8);
		return new HttpResponseData(
				statusCode,
				responseBody,
				connection.getHeaderField("Set-Cookie"),
				connection.getHeaderField("Location"));
	}

	private String sessionCookie(String previous, String setCookie) {
		if (setCookie == null) {
			return previous;
		}
		String cookie = setCookie.split(";", 2)[0];
		return cookie.equals("JSESSIONID=") ? null : cookie;
	}

	private long createUser(String username, String password) {
		String hash = passwordEncoder.encode(password);
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (username, username_normalized, password_hash)
				VALUES (?, ?, ?)
				RETURNING id
				""", Long.class, username, username, hash);
	}

	private UserPrincipal principal(long id, String username, String password) {
		String hash = jdbcTemplate.queryForObject(
				"SELECT password_hash FROM users WHERE id = ?", String.class, id);
		assertThat(passwordEncoder.matches(password, hash)).isTrue();
		return new UserPrincipal(id, username, username, hash);
	}

	private long createTrial(long ownerId, String title, String situation) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category)
				VALUES (?, ?, ?, 'A claim', 'B claim', 'OTHER')
				RETURNING id
				""", Long.class, ownerId, title, situation);
	}

	private int count(String table) {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
	}

	private int countByTrial(String table) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM " + table + " WHERE trial_id = ?",
				Integer.class,
				trialId);
	}

	private long trialIdFromRedirect(MvcResult result) {
		String redirectUrl = result.getResponse().getRedirectedUrl();
		assertThat(redirectUrl).startsWith("/trials/");
		return Long.parseLong(redirectUrl.substring("/trials/".length()));
	}

	private record HttpResponseData(int status, String body, String setCookie, String location) {
	}
}
