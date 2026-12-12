package com.example.my_web_app.controller;

import java.security.Principal;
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

import com.example.my_web_app.model.TrialSummary;
import com.example.my_web_app.repository.TrialRepository.TrialPage;
import com.example.my_web_app.service.TrialQueryService;

@Controller
public class HomeController {

	private static final int PAGE_SIZE = 10;

	private final TrialQueryService trialQueryService;

	public HomeController(TrialQueryService trialQueryService) {
		this.trialQueryService = trialQueryService;
	}

	@GetMapping("/")
	public ModelAndView home(Principal principal) {
		TrialPage page = trialQueryService.findNewestTrialsPage(null, null, PAGE_SIZE);
		ModelAndView modelAndView = createTrialListView("home", page);
		modelAndView.addObject("pageTitle", "ホーム");
		modelAndView.addObject("isAuthenticated", principal != null);
		return modelAndView;
	}

	@GetMapping(value = "/trials/newest", produces = "text/html;charset=UTF-8")
	public ModelAndView newestTrials(
			@RequestParam("createdAt") String createdAt,
			@RequestParam("id") String id,
			HttpServletResponse response) {
		Cursor cursor = parseCursor(createdAt, id);
		TrialPage page = trialQueryService.findNewestTrialsPage(
				cursor.createdAt(), cursor.id(), PAGE_SIZE);

		response.setCharacterEncoding("UTF-8");
		response.setContentType("text/html; charset=UTF-8");
		return createTrialListView("fragments/trial-list", page);
	}

	private ModelAndView createTrialListView(String viewName, TrialPage page) {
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
				"nextId", nextId));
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
