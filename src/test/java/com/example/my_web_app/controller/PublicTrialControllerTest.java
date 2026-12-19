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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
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
        jdbcTemplate.execute("TRUNCATE TABLE comments, votes, likes, trials, users RESTART IDENTITY CASCADE");
    }

    @Test
    void anonymousVisitorSeesAuthorNamesLinkedToUserPagesOnHome() throws Exception {
        long authorId = createUser("home-author");
        createTrial(authorId, "first trial", "situation", "claim A", "claim B");
        createTrial(authorId, "second trial", "situation", "claim A", "claim B");

        mockMvc.perform(get("/").with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(unauthenticated())
                .andExpect(content().string(containsString("first trial")))
                .andExpect(content().string(containsString("second trial")))
                .andExpect(xpath("(//a[@class='author-link'])[1]").string("home-author"))
                .andExpect(xpath("(//a[@class='author-link'])[1]/@href").string("/users/" + authorId))
                .andExpect(xpath("(//span[@class='category-badge'])[1]").string("その他"));
    }

    @Test
    void homeCategoryFilterShowsOnlyThatCategory() throws Exception {
        long authorId = createUser("filter-author");
        createTrialWith(authorId, "cheating trial", "CHEATING", true);
        createTrialWith(authorId, "money trial", "MONEY", true);

        mockMvc.perform(get("/").param("category", "CHEATING").with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("cheating trial")))
                .andExpect(content().string(not(containsString("money trial"))))
                .andExpect(xpath("//nav[@class='category-filter']/a[@aria-current='page']").string("浮気"))
                .andExpect(xpath("//ul[@id='trial-list']/@data-category").string("CHEATING"));

        mockMvc.perform(get("/").param("category", "VALUES").with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("このカテゴリの事件はまだありません。")));

        mockMvc.perform(get("/").param("category", "XXX").with(anonymous()))
                .andExpect(status().isBadRequest());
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
    void anonymousVisitorSeesTrialDetailsWithCategoryAndLinkedAuthor() throws Exception {
        long authorId = createUser("detail-author-name");
        long trialId = createTrialWith(authorId, "test trial", "MONEY", true);

        mockMvc.perform(get("/trials/{id}", trialId).with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(unauthenticated())
                .andExpect(content().string(containsString("test trial")))
                .andExpect(xpath("//*[@data-testid='vote-form']").doesNotExist())
                .andExpect(xpath("//*[@data-testid='vote-results-link']/@href")
                        .string("/trials/" + trialId + "/results"))
                .andExpect(xpath("//*[@data-testid='trial-category']").string("お金"))
                .andExpect(xpath("//*[@data-testid='trial-author']").string("detail-author-name"))
                .andExpect(xpath("//*[@data-testid='trial-author']/@href").string("/users/" + authorId))
                .andExpect(xpath("//*[@data-testid='comments-closed']").doesNotExist());
    }

    @Test
    void trialClosedToCommentsHidesTheFormAndShowsANotice() throws Exception {
        long authorId = createUser("closed-author");
        long viewerId = createUser("closed-viewer");
        long trialId = createTrialWith(authorId, "closed trial", "OTHER", false);
        UserPrincipal viewer = new UserPrincipal(viewerId, "closed-viewer", "closed-viewer", "test-password-hash");

        mockMvc.perform(get("/trials/{id}", trialId).with(user(viewer)))
                .andExpect(status().isOk())
                .andExpect(xpath("//*[@data-testid='comments-closed']")
                        .string("この事件はコメントを受け付けていません"))
                .andExpect(xpath("//*[@data-testid='comment-form']").doesNotExist());
    }

    @Test
    void commentOnTrialClosedToCommentsIsForbiddenAndNotSaved() throws Exception {
        long authorId = createUser("closed-post-author");
        long viewerId = createUser("closed-post-viewer");
        long trialId = createTrialWith(authorId, "closed trial", "OTHER", false);
        UserPrincipal viewer = new UserPrincipal(
                viewerId, "closed-post-viewer", "closed-post-viewer", "test-password-hash");

        mockMvc.perform(post("/trials/{id}/comments", trialId)
                        .with(user(viewer))
                        .with(csrf())
                        .param("body", "hello"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/trials/{id}/comments", trialId)
                        .with(user(viewer))
                        .with(csrf())
                        .param("body", ""))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/trials/{id}/comments", trialId)
                        .with(anonymous())
                        .with(csrf())
                        .param("body", "hello"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(countComments(trialId)).isZero();
    }

    @Test
    void commentOnTrialOpenToCommentsIsStillSaved() throws Exception {
        long authorId = createUser("open-post-author");
        long viewerId = createUser("open-post-viewer");
        long trialId = createTrialWith(authorId, "open trial", "OTHER", true);
        UserPrincipal viewer = new UserPrincipal(
                viewerId, "open-post-viewer", "open-post-viewer", "test-password-hash");

        mockMvc.perform(post("/trials/{id}/comments", trialId)
                        .with(user(viewer))
                        .with(csrf())
                        .param("body", "hello"))
                .andExpect(status().is3xxRedirection());

        assertThat(countComments(trialId)).isEqualTo(1);
    }

    @Test
    void authenticatedNonAuthorCanVoteAndSeeTheResultsLink() throws Exception {
        long authorId = createUser("detail-author");
        long voterId = createUser("detail-voter");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");
        UserPrincipal voter = new UserPrincipal(
                voterId, "detail-voter", "detail-voter", "test-password-hash");

        mockMvc.perform(get("/trials/{id}", trialId).with(user(voter)))
                .andExpect(status().isOk())
                .andExpect(xpath("//*[@data-testid='vote-form']").exists())
                .andExpect(xpath("//*[@data-testid='vote-form']//button[@name='choice']").nodeCount(3))
                .andExpect(xpath("//*[@data-testid='vote-form']//input[@name='_csrf']").exists())
                .andExpect(xpath("//*[@data-testid='vote-results-link']/@href")
                        .string("/trials/" + trialId + "/results"));
    }

    @Test
    void newlyRegisteredUserSeesVoteFormForAnotherUsersTrial() throws Exception {
        long authorId = createUser("registered-detail-author");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");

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
                "SELECT id FROM users WHERE username_normalized = ?", Long.class, "registered-detail-voter");
        assertThat(voterId).isNotEqualTo(authorId);

        mockMvc.perform(get("/trials/{id}", trialId).session(session))
                .andExpect(status().isOk())
                .andExpect(xpath("//*[@data-testid='vote-form']").exists())
                .andExpect(xpath("//*[@data-testid='vote-form']//button[@name='choice']").nodeCount(3))
                .andExpect(xpath("//*[@data-testid='vote-results-link']/@href")
                        .string("/trials/" + trialId + "/results"));
    }

    @Test
    void trialAuthorDoesNotSeeVoteFormAndCanSeeTheResultsLink() throws Exception {
        long authorId = createUser("detail-own-author");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");
        UserPrincipal author = new UserPrincipal(
                authorId, "detail-own-author", "detail-own-author", "test-password-hash");

        mockMvc.perform(get("/trials/{id}", trialId).with(user(author)))
                .andExpect(status().isOk())
                .andExpect(xpath("//*[@data-testid='vote-form']").doesNotExist())
                .andExpect(xpath("//*[@data-testid='vote-results-link']/@href")
                        .string("/trials/" + trialId + "/results"))
                .andExpect(content().string(containsString("あなたの投稿です。投票はできません。")));
    }

    @Test
    void viewerWhoHasNotVotedGetsNoVoteCountsPercentagesOrVerdictInThePage() throws Exception {
        long authorId = createUser("hidden-author");
        long viewerId = createUser("hidden-viewer");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");
        insertVotes(trialId, 6, 2, 2);
        UserPrincipal viewer = new UserPrincipal(viewerId, "hidden-viewer", "hidden-viewer", "test-password-hash");

        mockMvc.perform(get("/trials/{id}", trialId).with(user(viewer)))
                .andExpect(status().isOk())
                .andExpect(xpath("//section[@id='balance-vote']/@data-show-results").string("false"))
                .andExpect(xpath("//section[@id='balance-vote']/@data-can-vote").string("true"))
                .andExpect(xpath("//section[@id='balance-vote']/@data-verdict").string("NONE"))
                .andExpect(xpath("//section[@id='balance-vote']/@style").string("--tilt: 0deg"))
                .andExpect(xpath("//*[@data-testid='balance-verdict']").doesNotExist())
                .andExpect(xpath("//*[@data-testid='balance-count-a']").doesNotExist())
                .andExpect(xpath("//*[@data-testid='balance-count-neither']").doesNotExist())
                .andExpect(xpath("//*[@data-testid='balance-count-b']").doesNotExist())
                .andExpect(xpath("//*[@data-testid='balance-summary']").doesNotExist())
                .andExpect(content().string(allOf(
                        not(containsString("6票")),
                        not(containsString("2票")),
                        not(containsString("60%")),
                        not(containsString("20%")),
                        not(containsString("両成敗")),
                        not(containsString("まだ投票がありません")),
                        not(containsString("判決：")))));
    }

    @Test
    void viewerWhoHasNotVotedSeesThreeVoteButtonsInOrderWithNoneSelected() throws Exception {
        long authorId = createUser("buttons-author");
        long viewerId = createUser("buttons-viewer");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");
        UserPrincipal viewer = new UserPrincipal(viewerId, "buttons-viewer", "buttons-viewer", "test-password-hash");

        mockMvc.perform(get("/trials/{id}", trialId).with(user(viewer)))
                .andExpect(status().isOk())
                .andExpect(xpath("//form[@id='balance-form']/@action").string("/trials/" + trialId + "/vote"))
                .andExpect(xpath("//form[@id='balance-form']/@method").string("post"))
                .andExpect(xpath("//form[@id='balance-form']//input[@name='_csrf']").exists())
                .andExpect(xpath("(//form[@id='balance-form']//button)[1]/@value").string("A_BAD"))
                .andExpect(xpath("(//form[@id='balance-form']//button)[1]/@aria-label").string("Aが悪い"))
                .andExpect(xpath("(//form[@id='balance-form']//button)[2]/@value").string("NEITHER"))
                .andExpect(xpath("(//form[@id='balance-form']//button)[2]/@aria-label").string("どちらも悪くない"))
                .andExpect(xpath("(//form[@id='balance-form']//button)[3]/@value").string("B_BAD"))
                .andExpect(xpath("(//form[@id='balance-form']//button)[3]/@aria-label").string("Bが悪い"))
                .andExpect(xpath("//form[@id='balance-form']//button[@aria-pressed='true']").doesNotExist())
                .andExpect(xpath("//form[@id='balance-form']//button[@aria-pressed='false']").nodeCount(3))
                .andExpect(xpath("//p[@id='balance-status'][@role='status']").exists())
                .andExpect(xpath("//*[@data-testid='balance-login-hint']").doesNotExist());
    }

    @Test
    void viewerWhoVotedSeesTiltCountsSummaryAndTheirOwnChoice() throws Exception {
        long authorId = createUser("voted-author");
        long viewerId = createUser("voted-viewer");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");
        insertVotes(trialId, 6, 2, 2);
        jdbcTemplate.update("INSERT INTO votes (user_id, trial_id, choice) VALUES (?, ?, 'B_BAD')", viewerId, trialId);
        UserPrincipal viewer = new UserPrincipal(viewerId, "voted-viewer", "voted-viewer", "test-password-hash");

        // A=6, B=3, N=2 (11 votes): 55% / 27% / 18%, tilt 18 x 3 / 11 = -4.9
        mockMvc.perform(get("/trials/{id}", trialId).with(user(viewer)))
                .andExpect(status().isOk())
                .andExpect(xpath("//section[@id='balance-vote']/@data-show-results").string("true"))
                .andExpect(xpath("//section[@id='balance-vote']/@data-can-vote").string("true"))
                .andExpect(xpath("//section[@id='balance-vote']/@data-verdict").string("A_BAD"))
                .andExpect(xpath("//section[@id='balance-vote']/@style").string("--tilt: -4.9deg"))
                .andExpect(xpath("//form[@id='balance-form']//button[@aria-pressed='true']/@value").string("B_BAD"))
                .andExpect(xpath("//form[@id='balance-form']//button[@aria-pressed='true']").nodeCount(1))
                .andExpect(xpath("//*[@data-testid='balance-count-a']").string("6票（55%）"))
                .andExpect(xpath("//*[@data-testid='balance-count-neither']").string("2票（18%）"))
                .andExpect(xpath("//*[@data-testid='balance-count-b']").string("3票（27%）"))
                .andExpect(xpath("//*[@data-testid='balance-verdict']").doesNotExist())
                .andExpect(xpath("//*[@data-testid='balance-summary']").string(
                        "判決：Aが悪い。Aが悪い 6票（55%）、どちらも悪くない 2票（18%）、Bが悪い 3票（27%）"));
    }

    @Test
    void anonymousVisitorSeesTheTiltedBalanceAndCountsButCannotVote() throws Exception {
        long authorId = createUser("anonymous-balance-author");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");
        insertVotes(trialId, 6, 2, 2);

        mockMvc.perform(get("/trials/{id}", trialId).with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(xpath("//section[@id='balance-vote']/@data-show-results").string("true"))
                .andExpect(xpath("//section[@id='balance-vote']/@data-can-vote").string("false"))
                .andExpect(xpath("//section[@id='balance-vote']/@data-verdict").string("A_BAD"))
                .andExpect(xpath("//section[@id='balance-vote']/@style").string("--tilt: -7.2deg"))
                .andExpect(xpath("//form[@id='balance-form']").doesNotExist())
                .andExpect(xpath("//section[@id='balance-vote']//button").doesNotExist())
                .andExpect(xpath("//div[@class='balance-controls'][@aria-hidden='true']/div").nodeCount(3))
                .andExpect(xpath("//*[@data-testid='balance-count-a']").string("6票（60%）"))
                .andExpect(xpath("//*[@data-testid='balance-count-neither']").string("2票（20%）"))
                .andExpect(xpath("//*[@data-testid='balance-count-b']").string("2票（20%）"))
                .andExpect(xpath("//*[@data-testid='balance-login-hint']").string("ログインすると投票できます。"))
                .andExpect(xpath("//*[@data-testid='balance-login-hint']/a/@href").string("/login"));
    }

    @Test
    void trialAuthorSeesResultsWithoutVoteButtonsOrLoginHint() throws Exception {
        long authorId = createUser("balance-own-author");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");
        insertVotes(trialId, 2, 6, 2);
        UserPrincipal author = new UserPrincipal(
                authorId, "balance-own-author", "balance-own-author", "test-password-hash");

        mockMvc.perform(get("/trials/{id}", trialId).with(user(author)))
                .andExpect(status().isOk())
                .andExpect(xpath("//section[@id='balance-vote']/@data-show-results").string("true"))
                .andExpect(xpath("//section[@id='balance-vote']/@data-can-vote").string("false"))
                .andExpect(xpath("//section[@id='balance-vote']/@data-verdict").string("B_BAD"))
                .andExpect(xpath("//section[@id='balance-vote']/@style").string("--tilt: 7.2deg"))
                .andExpect(xpath("//section[@id='balance-vote']//button").doesNotExist())
                .andExpect(xpath("//*[@data-testid='balance-count-b']").string("6票（60%）"))
                .andExpect(xpath("//*[@data-testid='balance-login-hint']").doesNotExist())
                .andExpect(content().string(containsString("あなたの投稿です。投票はできません。")));
    }

    @Test
    void tiedVotesShowALevelBalanceWithADrawVerdict() throws Exception {
        long authorId = createUser("draw-author");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");
        insertVotes(trialId, 3, 3, 1);

        mockMvc.perform(get("/trials/{id}", trialId).with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(xpath("//section[@id='balance-vote']/@data-verdict").string("DRAW"))
                .andExpect(xpath("//section[@id='balance-vote']/@style").string("--tilt: 0deg"))
                .andExpect(xpath("//*[@data-testid='balance-verdict']").string("両成敗"))
                .andExpect(xpath("//*[@data-testid='balance-summary']").string(
                        "判決：両成敗。Aが悪い 3票（43%）、どちらも悪くない 1票（14%）、Bが悪い 3票（43%）"));
    }

    @Test
    void trialWithNoVotesShowsALevelBalanceAndNoVotesYet() throws Exception {
        long authorId = createUser("no-votes-author");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");

        mockMvc.perform(get("/trials/{id}", trialId).with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(xpath("//section[@id='balance-vote']/@data-verdict").string("NONE"))
                .andExpect(xpath("//section[@id='balance-vote']/@style").string("--tilt: 0deg"))
                .andExpect(xpath("//*[@data-testid='balance-verdict']").string("まだ投票がありません"))
                .andExpect(xpath("//*[@data-testid='balance-count-a']").string("0票"))
                .andExpect(xpath("//*[@data-testid='balance-count-neither']").string("0票"))
                .andExpect(xpath("//*[@data-testid='balance-count-b']").string("0票"))
                .andExpect(content().string(not(containsString("両成敗"))));
    }

    @Test
    void anonymousVisitorCanViewNoVoteResultMessage() throws Exception {
        long authorId = createUser("zero-vote-private-author");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");

        mockMvc.perform(get("/trials/{id}/results", trialId).with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(unauthenticated())
                .andExpect(xpath("//*[@data-testid='vote-results-chart']").doesNotExist())
                .andExpect(content().string(not(containsString("zero-vote-private-author"))));
    }

    @Test
    void anonymousVisitorCanViewVoteCountsAndRoundedPercentagesForAllChoices() throws Exception {
        long authorId = createUser("voted-private-author");
        long trialId = createTrial(authorId, "test trial", "situation", "claim A", "claim B");
        insertVotes(trialId, 3, 2, 2);

        mockMvc.perform(get("/trials/{id}/results", trialId).with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(unauthenticated())
                .andExpect(xpath("//*[@data-vote-choice='A_BAD']").string(allOf(
                        containsString("3"), containsString("43%"))))
                .andExpect(xpath("//*[@data-vote-choice='B_BAD']").string(allOf(
                        containsString("2"), containsString("29%"))))
                .andExpect(xpath("//*[@data-vote-choice='NEITHER']").string(allOf(
                        containsString("2"), containsString("29%"))))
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
                INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category)
                VALUES (?, ?, ?, ?, ?, 'OTHER')
                RETURNING id
                """, Long.class, authorId, title, situation, claimA, claimB);
    }

    private long createTrialWith(long authorId, String title, String category, boolean allowComments) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO trials (author_id, title, situation, claim_a, claim_b, category, allow_comments)
                VALUES (?, ?, 'situation', 'claim A', 'claim B', ?, ?)
                RETURNING id
                """, Long.class, authorId, title, category, allowComments);
    }

    private int countComments(long trialId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM comments WHERE trial_id = ?", Integer.class, trialId);
    }

    private void insertVotes(long trialId, int aBadVotes, int bBadVotes, int neitherVotes) {
        insertVotesForChoice(trialId, "A_BAD", aBadVotes, "a-voter-");
        insertVotesForChoice(trialId, "B_BAD", bBadVotes, "b-voter-");
        insertVotesForChoice(trialId, "NEITHER", neitherVotes, "neither-voter-");
    }

    private void insertVotesForChoice(long trialId, String choice, int count, String usernamePrefix) {
        for (int index = 0; index < count; index++) {
            long voterId = createUser(usernamePrefix + index);
            jdbcTemplate.update("INSERT INTO votes (user_id, trial_id, choice) VALUES (?, ?, ?)",
                    voterId, trialId, choice);
        }
    }
}
