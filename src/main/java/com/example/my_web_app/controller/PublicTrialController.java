package com.example.my_web_app.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import com.example.my_web_app.model.TrialDetail;
import com.example.my_web_app.model.TrialResults;
import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.LikeService;
import com.example.my_web_app.service.TrialQueryService;

@Controller
public class PublicTrialController {

	private static final String NO_VOTES_MESSAGE = "まだ投票がありません";

	private final TrialQueryService trialQueryService;
	private final LikeService likeService;

	@Autowired
	public PublicTrialController(TrialQueryService trialQueryService, LikeService likeService) {
		this.trialQueryService = trialQueryService;
		this.likeService = likeService;
	}

	@GetMapping("/trials/{id}")
	public ModelAndView detail(@PathVariable("id") long trialId, Authentication authentication) {
		TrialDetail trial = trialQueryService.findPublicTrialDetail(trialId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		UserPrincipal userPrincipal = authenticatedUser(authentication);
		boolean isAuthenticated = userPrincipal != null;
		boolean isAuthor = isAuthenticated
				&& trialQueryService.isTrialAuthor(trialId, userPrincipal.id());
		boolean isLiked = isAuthenticated
				&& likeService.isLiked(userPrincipal.id(), trialId);

		ModelAndView modelAndView = new ModelAndView("trial/detail");
		modelAndView.addObject("trial", trial);
		modelAndView.addObject("pageTitle", trial.title());
		modelAndView.addObject("isAuthenticated", isAuthenticated);
		modelAndView.addObject("isAuthor", isAuthor);
		modelAndView.addObject("isLiked", isLiked);
		return modelAndView;
	}

	@GetMapping("/trials/{id}/results")
	public ModelAndView results(@PathVariable("id") long trialId, Authentication authentication) {
		TrialResults results = trialQueryService.findTrialResults(trialId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		boolean showChart = results.totalVotes() > 0;

		ModelAndView modelAndView = new ModelAndView("trial/results");
		modelAndView.addObject("results", results);
		modelAndView.addObject("showChart", showChart);
		modelAndView.addObject("noVotesMessage", showChart ? "" : NO_VOTES_MESSAGE);
		modelAndView.addObject("pageTitle", "投票結果");
		modelAndView.addObject("isAuthenticated", authenticatedUser(authentication) != null);
		return modelAndView;
	}

	private UserPrincipal authenticatedUser(Authentication authentication) {
		if (authentication == null
				|| !authentication.isAuthenticated()
				|| authentication instanceof AnonymousAuthenticationToken
				|| !(authentication.getPrincipal() instanceof UserPrincipal userPrincipal)) {
			return null;
		}
		return userPrincipal;
	}
}
