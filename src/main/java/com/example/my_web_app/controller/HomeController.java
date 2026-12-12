package com.example.my_web_app.controller;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
import com.example.my_web_app.service.LikeService;
import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.AnonymousAuthenticationToken;

@Controller
public class HomeController {

	private static final int PAGE_SIZE = 10;

	private final TrialQueryService trialQueryService;
	private final LikeService likeService;

	public HomeController(TrialQueryService trialQueryService, LikeService likeService) {
		this.trialQueryService = trialQueryService;
		this.likeService = likeService;
	}

	@GetMapping("/")
	public ModelAndView home(Authentication authentication) {
		TrialPage page = trialQueryService.findNewestTrialsPage(null, null, PAGE_SIZE);
		ModelAndView modelAndView = createTrialListView("home", page);
		modelAndView.addObject("pageTitle", "ホーム");
		addLikeState(modelAndView, page, authentication);
		return modelAndView;
	}

	@GetMapping(value = "/trials/newest", produces = "text/html;charset=UTF-8")
	public ModelAndView newestTrials(
			@RequestParam("createdAt") String createdAt,
			@RequestParam("id") String id,
			HttpServletResponse response, Authentication authentication) {
		Cursor cursor = parseCursor(createdAt, id);
		TrialPage page = trialQueryService.findNewestTrialsPage(
				cursor.createdAt(), cursor.id(), PAGE_SIZE);

		response.setCharacterEncoding("UTF-8");
		response.setContentType("text/html; charset=UTF-8");
		ModelAndView modelAndView = createTrialListView("fragments/trial-list", page);
		addLikeState(modelAndView, page, authentication);
		return modelAndView;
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

	private void addLikeState(ModelAndView modelAndView, TrialPage page, Authentication authentication) {
		UserPrincipal user = authentication != null
				&& authentication.isAuthenticated()
				&& !(authentication instanceof AnonymousAuthenticationToken)
				&& authentication.getPrincipal() instanceof UserPrincipal principal
				? principal
				: null;
		modelAndView.addObject("isAuthenticated", user != null);
		Set<Long> likedTrialIds = user == null ? Set.of() : page.trials().stream()
				.filter(trial -> likeService.isLiked(user.id(), trial.id()))
				.map(TrialSummary::id)
				.collect(java.util.stream.Collectors.toSet());
		modelAndView.addObject("likedTrialIds", likedTrialIds);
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
