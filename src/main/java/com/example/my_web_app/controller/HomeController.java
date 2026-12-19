package com.example.my_web_app.controller;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import com.example.my_web_app.model.TrialCategory;
import com.example.my_web_app.model.TrialSummary;
import com.example.my_web_app.repository.TrialRepository.TrialPage;
import com.example.my_web_app.service.TrialQueryService;
import org.springframework.security.core.Authentication;

@Controller
public class HomeController {

	private static final int PAGE_SIZE = 10;

	private final TrialQueryService trialQueryService;
	private final LikeViewSupport likeViewSupport;

	public HomeController(TrialQueryService trialQueryService, LikeViewSupport likeViewSupport) {
		this.trialQueryService = trialQueryService;
		this.likeViewSupport = likeViewSupport;
	}

	@GetMapping("/")
	public ModelAndView home(
			@RequestParam(name = "category", required = false) String categoryCode,
			Authentication authentication) {
		TrialCategory category = parseCategory(categoryCode);
		TrialPage page = trialQueryService.findNewestTrialsPage(category, null, null, PAGE_SIZE);
		ModelAndView modelAndView = createTrialListView("home", page, category);
		modelAndView.addObject("pageTitle", "ホーム");
		modelAndView.addObject("categories", TrialCategory.values());
		addLikeState(modelAndView, page, authentication);
		return modelAndView;
	}

	@GetMapping(value = "/trials/newest", produces = "text/html;charset=UTF-8")
	public ModelAndView newestTrials(
			@RequestParam("createdAt") String createdAt,
			@RequestParam("id") String id,
			@RequestParam(name = "category", required = false) String categoryCode,
			HttpServletResponse response, Authentication authentication) {
		TrialCategory category = parseCategory(categoryCode);
		Cursor cursor = parseCursor(createdAt, id);
		TrialPage page = trialQueryService.findNewestTrialsPage(
				category, cursor.createdAt(), cursor.id(), PAGE_SIZE);

		response.setCharacterEncoding("UTF-8");
		response.setContentType("text/html; charset=UTF-8");
		ModelAndView modelAndView = createTrialListView("fragments/trial-list", page, category);
		addLikeState(modelAndView, page, authentication);
		return modelAndView;
	}

	// No value or an empty value means "all categories"; anything outside the fixed list is a 400.
	private TrialCategory parseCategory(String categoryCode) {
		if (categoryCode == null || categoryCode.isEmpty()) {
			return null;
		}
		return TrialCategory.fromCode(categoryCode)
				.orElseThrow(() -> new ResponseStatusException(
						HttpStatus.BAD_REQUEST, "Unknown trial category."));
	}

	private ModelAndView createTrialListView(String viewName, TrialPage page, TrialCategory category) {
		List<TrialSummary> trials = page.trials();
		boolean hasMore = page.hasMore() && !trials.isEmpty();
		String nextCreatedAt = "";
		String nextId = "";
		if (hasMore) {
			TrialSummary lastTrial = trials.get(trials.size() - 1);
			nextCreatedAt = lastTrial.createdAt().toString();
			nextId = Long.toString(lastTrial.id());
		}

		return new ModelAndView(viewName, Map.of(
				"trials", trials,
				"hasMore", hasMore,
				"nextCreatedAt", nextCreatedAt,
				"nextId", nextId,
				"selectedCategory", category == null ? "" : category.code()));
	}

	private void addLikeState(ModelAndView modelAndView, TrialPage page, Authentication authentication) {
		likeViewSupport.addLikeState(
				modelAndView, page.trials(), likeViewSupport.currentUser(authentication));
	}

	private Cursor parseCursor(String createdAt, String id) {
		try {
			OffsetDateTime cursorCreatedAt = OffsetDateTime.parse(createdAt);
			long cursorId = Long.parseLong(id);
			if (cursorId <= 0) {
				throw new NumberFormatException("ID must be positive.");
			}
			return new Cursor(cursorCreatedAt, cursorId);
		} catch (DateTimeParseException | NumberFormatException exception) {
			throw new ResponseStatusException(
					HttpStatus.BAD_REQUEST, "Invalid pagination cursor.", exception);
		}
	}

	private record Cursor(OffsetDateTime createdAt, long id) {
	}
}
