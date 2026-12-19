package com.example.my_web_app.controller;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.View;

import com.example.my_web_app.model.BalanceVerdict;
import com.example.my_web_app.model.BalanceView;
import com.example.my_web_app.model.TrialCategory;
import com.example.my_web_app.model.TrialDetail;
import com.example.my_web_app.model.TrialResults;
import com.example.my_web_app.model.TrialResults.ChoiceResult;
import com.example.my_web_app.service.LikeService;
import com.example.my_web_app.service.CommentService;
import com.example.my_web_app.service.TrialQueryService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PublicTrialControllerUnitTest {

	private TrialQueryService trialQueryService;
	private LikeService likeService;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		trialQueryService = mock(TrialQueryService.class);
		likeService = mock(LikeService.class);
		mockMvc = MockMvcBuilders.standaloneSetup(new PublicTrialController(
				trialQueryService, likeService, mock(CommentService.class)))
				.setControllerAdvice(new GlobalExceptionHandler())
				.setViewResolvers((viewName, locale) -> new View() {
					@Override
					public String getContentType() {
						return null;
					}

					@Override
					public void render(
							Map<String, ?> model,
							HttpServletRequest request,
							HttpServletResponse response) {
					}
				})
				.build();
	}

	@Test
	void anonymousVisitorReceivesPublicTrialDetailsWithoutPrivateUserData() throws Exception {
		TrialDetail trial = new TrialDetail(
				12L, "タイトル", "状況", "Aの主張", "Bの主張",
				OffsetDateTime.parse("2026-11-07T10:00:00Z"), 4L,
				3L, "author-name", TrialCategory.OTHER, true);
		when(trialQueryService.findPublicTrialDetail(12L)).thenReturn(Optional.of(trial));
		BalanceView balance = new BalanceView(
				12L,
				new TrialResults(
						0,
						new ChoiceResult(0, Optional.empty()),
						new ChoiceResult(0, Optional.empty()),
						new ChoiceResult(0, Optional.empty())),
				BalanceVerdict.NONE, 0.0, Optional.empty(), false, true);
		when(trialQueryService.findBalanceView(12L, null)).thenReturn(Optional.of(balance));

		MvcResult result = mockMvc.perform(get("/trials/12"))
				.andExpect(status().isOk())
				.andReturn();

		ModelAndView modelAndView = result.getModelAndView();
		assertThat(modelAndView.getViewName()).isEqualTo("trial/detail");
		assertThat(modelAndView.getModel())
				.containsEntry("trial", trial)
				.containsEntry("pageTitle", "タイトル")
				.containsEntry("isAuthenticated", false)
				.containsEntry("balance", balance)
				.doesNotContainKeys("username", "author", "email", "password");
		verify(trialQueryService).findPublicTrialDetail(12L);
		verify(trialQueryService).findBalanceView(12L, null);
	}

	@Test
	void passesVoteCountsAndPercentagesAndEnablesChartWhenVotesExist() throws Exception {
		TrialResults results = new TrialResults(
				7,
				new ChoiceResult(3, Optional.of(43)),
				new ChoiceResult(2, Optional.of(29)),
				new ChoiceResult(2, Optional.of(29)));
		when(trialQueryService.findTrialResults(12L)).thenReturn(Optional.of(results));

		MvcResult result = mockMvc.perform(get("/trials/12/results"))
				.andExpect(status().isOk())
				.andReturn();

		ModelAndView modelAndView = result.getModelAndView();
		assertThat(modelAndView.getViewName()).isEqualTo("trial/results");
		assertThat(modelAndView.getModel())
				.containsEntry("results", results)
				.containsEntry("showChart", true)
				.containsEntry("noVotesMessage", "")
				.containsEntry("isAuthenticated", false)
				.doesNotContainKeys("username", "author", "email", "password");
		assertThat(results.aBad().voteCount()).isEqualTo(3);
		assertThat(results.aBad().percentage()).contains(43);
		assertThat(results.bBad().voteCount()).isEqualTo(2);
		assertThat(results.bBad().percentage()).contains(29);
		assertThat(results.neither().voteCount()).isEqualTo(2);
		assertThat(results.neither().percentage()).contains(29);
		assertThat(results.totalVotes()).isEqualTo(7);
		verify(trialQueryService).findTrialResults(12L);
	}

	@Test
	void passesNoVoteMessageAndDisablesChartWhenThereAreNoVotes() throws Exception {
		TrialResults results = new TrialResults(
				0,
				new ChoiceResult(0, Optional.empty()),
				new ChoiceResult(0, Optional.empty()),
				new ChoiceResult(0, Optional.empty()));
		when(trialQueryService.findTrialResults(13L)).thenReturn(Optional.of(results));

		MvcResult result = mockMvc.perform(get("/trials/13/results"))
				.andExpect(status().isOk())
				.andReturn();

		assertThat(result.getModelAndView().getModel())
				.containsEntry("results", results)
				.containsEntry("showChart", false)
				.containsEntry("noVotesMessage", "まだ投票がありません");
	}

	@Test
	void returnsNotFoundWhenTrialOrResultsDoNotExist() throws Exception {
		when(trialQueryService.findPublicTrialDetail(99L)).thenReturn(Optional.empty());
		when(trialQueryService.findTrialResults(99L)).thenReturn(Optional.empty());

		mockMvc.perform(get("/trials/99"))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/trials/99/results"))
				.andExpect(status().isNotFound());
	}

	@Test
	void rejectsMalformedTrialIdWithBadRequest() throws Exception {
		mockMvc.perform(get("/trials/not-a-number"))
				.andExpect(status().isBadRequest());
		verifyNoInteractions(trialQueryService);
	}
}
