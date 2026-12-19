package com.example.my_web_app.controller;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.View;

import com.example.my_web_app.model.TrialCategory;
import com.example.my_web_app.model.TrialSummary;
import com.example.my_web_app.repository.TrialRepository.TrialPage;
import com.example.my_web_app.service.LikeService;
import com.example.my_web_app.service.TrialQueryService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HomeControllerTest {

	private static final OffsetDateTime CREATED_AT = OffsetDateTime.parse("2026-11-07T10:00:00Z");

	private TrialQueryService trialQueryService;
	private LikeService likeService;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		trialQueryService = mock(TrialQueryService.class);
		likeService = mock(LikeService.class);
		mockMvc = MockMvcBuilders.standaloneSetup(
						new HomeController(trialQueryService, new LikeViewSupport(likeService)))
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
	void anonymousVisitorCanViewAnEmptyHomePage() throws Exception {
		when(trialQueryService.findNewestTrialsPage(null, null, null, 10))
				.thenReturn(new TrialPage(List.of(), false));

		MvcResult result = mockMvc.perform(get("/"))
				.andExpect(status().isOk())
				.andReturn();

		ModelAndView modelAndView = result.getModelAndView();
		assertThat(modelAndView.getViewName()).isEqualTo("home");
		assertThat(modelAndView.getModel())
				.containsEntry("trials", List.of())
				.containsEntry("hasMore", false)
				.containsEntry("nextCreatedAt", "")
				.containsEntry("nextId", "")
				.containsEntry("isAuthenticated", false);
		verify(trialQueryService).findNewestTrialsPage(null, null, null, 10);
	}

	@Test
	void homePageWithTenTrialsHasNoNextCursorWhenThereIsNoMoreData() throws Exception {
		List<TrialSummary> trials = trialsWithIds(30, 21);
		when(trialQueryService.findNewestTrialsPage(null, null, null, 10))
				.thenReturn(new TrialPage(trials, false));

		MvcResult result = mockMvc.perform(get("/"))
				.andExpect(status().isOk())
				.andReturn();

		assertThat(result.getModelAndView().getModel())
				.containsEntry("trials", trials)
				.containsEntry("hasMore", false)
				.containsEntry("nextCreatedAt", "")
				.containsEntry("nextId", "");
	}

	@Test
	void homePageWithMoreTrialsUsesTheLastDisplayedTrialAsCursor() throws Exception {
		List<TrialSummary> trials = trialsWithIds(30, 21);
		when(trialQueryService.findNewestTrialsPage(null, null, null, 10))
				.thenReturn(new TrialPage(trials, true));

		MvcResult result = mockMvc.perform(get("/"))
				.andExpect(status().isOk())
				.andReturn();

		assertThat(result.getModelAndView().getModel())
				.containsEntry("trials", trials)
				.containsEntry("hasMore", true)
				.containsEntry("nextCreatedAt", CREATED_AT.toString())
				.containsEntry("nextId", "21");
	}

	@Test
	void newestTrialsReturnsPartialHtmlAndClearsCursorOnLastPage() throws Exception {
		List<TrialSummary> trials = trialsWithIds(20, 19);
		when(trialQueryService.findNewestTrialsPage(null, CREATED_AT, 7L, 10))
				.thenReturn(new TrialPage(trials, false));

		MvcResult result = mockMvc.perform(get("/trials/newest")
						.param("createdAt", CREATED_AT.toString())
						.param("id", "7"))
				.andExpect(status().isOk())
				.andReturn();

		assertThat(result.getModelAndView().getViewName()).isEqualTo("fragments/trial-list");
		assertThat(result.getModelAndView().getModel())
				.containsEntry("trials", trials)
				.containsEntry("hasMore", false)
				.containsEntry("nextCreatedAt", "")
				.containsEntry("nextId", "");
		assertThat(result.getResponse().getContentType()).startsWith(MediaType.TEXT_HTML_VALUE);
		assertThat(result.getResponse().getCharacterEncoding()).isEqualTo("UTF-8");
		verify(trialQueryService).findNewestTrialsPage(null, CREATED_AT, 7L, 10);
	}

	@Test
	void homeFiltersByCategoryAndMarksItSelected() throws Exception {
		List<TrialSummary> trials = trialsWithIds(5, 5);
		when(trialQueryService.findNewestTrialsPage(TrialCategory.CHEATING, null, null, 10))
				.thenReturn(new TrialPage(trials, false));

		MvcResult result = mockMvc.perform(get("/").param("category", "CHEATING"))
				.andExpect(status().isOk())
				.andReturn();

		assertThat(result.getModelAndView().getModel())
				.containsEntry("trials", trials)
				.containsEntry("selectedCategory", "CHEATING");
		verify(trialQueryService).findNewestTrialsPage(TrialCategory.CHEATING, null, null, 10);
	}

	@Test
	void homeWithoutCategoryShowsAllCategories() throws Exception {
		when(trialQueryService.findNewestTrialsPage(null, null, null, 10))
				.thenReturn(new TrialPage(List.of(), false));

		MvcResult result = mockMvc.perform(get("/"))
				.andExpect(status().isOk())
				.andReturn();

		assertThat(result.getModelAndView().getModel())
				.containsEntry("selectedCategory", "")
				.containsKey("categories");
	}

	@Test
	void homeRejectsUnknownCategoryWithBadRequest() throws Exception {
		mockMvc.perform(get("/").param("category", "XXX"))
				.andExpect(status().isBadRequest());
		verifyNoInteractions(trialQueryService);
	}

	@Test
	void newestTrialsKeepsTheCategoryFilter() throws Exception {
		List<TrialSummary> trials = trialsWithIds(4, 3);
		when(trialQueryService.findNewestTrialsPage(TrialCategory.MONEY, CREATED_AT, 7L, 10))
				.thenReturn(new TrialPage(trials, false));

		MvcResult result = mockMvc.perform(get("/trials/newest")
						.param("createdAt", CREATED_AT.toString())
						.param("id", "7")
						.param("category", "MONEY"))
				.andExpect(status().isOk())
				.andReturn();

		assertThat(result.getModelAndView().getModel())
				.containsEntry("trials", trials)
				.containsEntry("selectedCategory", "MONEY");
		verify(trialQueryService).findNewestTrialsPage(TrialCategory.MONEY, CREATED_AT, 7L, 10);
	}

	@Test
	void newestTrialsRejectsUnknownCategoryWithBadRequest() throws Exception {
		mockMvc.perform(get("/trials/newest")
						.param("createdAt", CREATED_AT.toString())
						.param("id", "7")
						.param("category", "XXX"))
				.andExpect(status().isBadRequest());
		verifyNoInteractions(trialQueryService);
	}

	@Test
	void newestTrialsRejectsMalformedAndMissingCursorsWithBadRequest() throws Exception {
		mockMvc.perform(get("/trials/newest")
						.param("createdAt", "not-a-date")
						.param("id", "1"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get("/trials/newest")
						.param("createdAt", CREATED_AT.toString())
						.param("id", "0"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get("/trials/newest").param("id", "1"))
				.andExpect(status().isBadRequest());
		verifyNoInteractions(trialQueryService);
	}

	private List<TrialSummary> trialsWithIds(long firstId, long lastId) {
		return java.util.stream.LongStream.iterate(firstId, id -> id - 1)
				.limit(firstId - lastId + 1)
				.mapToObj(id -> new TrialSummary(
						id, "trial-" + id, CREATED_AT, 0, 1L, "author", TrialCategory.OTHER))
				.toList();
	}
}
