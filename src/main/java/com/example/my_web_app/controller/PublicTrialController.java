package com.example.my_web_app.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import jakarta.validation.Valid;

import com.example.my_web_app.model.BalanceView;
import com.example.my_web_app.model.CommentForm;
import com.example.my_web_app.model.TrialDetail;
import com.example.my_web_app.model.TrialResults;
import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.CommentService;
import com.example.my_web_app.service.LikeService;
import com.example.my_web_app.service.TrialQueryService;

@Controller
public class PublicTrialController {

	private static final String NO_VOTES_MESSAGE = "まだ投票がありません";

	private final TrialQueryService trialQueryService;
	private final LikeService likeService;
	private final CommentService commentService;

	@Autowired
	public PublicTrialController(TrialQueryService trialQueryService, LikeService likeService,
			CommentService commentService) {
		this.trialQueryService = trialQueryService;
		this.likeService = likeService;
		this.commentService = commentService;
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
		BalanceView balance = trialQueryService
				.findBalanceView(trialId, isAuthenticated ? userPrincipal.id() : null)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

		ModelAndView modelAndView = new ModelAndView("trial/detail");
		modelAndView.addObject("trial", trial);
		modelAndView.addObject("pageTitle", trial.title());
		modelAndView.addObject("isAuthenticated", isAuthenticated);
		modelAndView.addObject("isAuthor", isAuthor);
		modelAndView.addObject("isLiked", isLiked);
		modelAndView.addObject("balance", balance);
		modelAndView.addObject("comments", commentService.findByTrialId(trialId));
		modelAndView.addObject("commentForm", new CommentForm());
		return modelAndView;
	}

	@PostMapping("/trials/{id}/comments")
	public ModelAndView addComment(
			@PathVariable("id") long trialId,
			@Valid @ModelAttribute("commentForm") CommentForm form,
			BindingResult bindingResult,
			Authentication authentication) {
		UserPrincipal userPrincipal = authenticatedUser(authentication);
		if (userPrincipal == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		}
		TrialDetail trial = trialQueryService.findPublicTrialDetail(trialId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (!trial.allowComments()) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		if (bindingResult.hasErrors()) {
			ModelAndView modelAndView = detail(trialId, authentication);
			modelAndView.addObject("commentForm", form);
			modelAndView.addObject(BindingResult.MODEL_KEY_PREFIX + "commentForm", bindingResult);
			modelAndView.setStatus(HttpStatus.BAD_REQUEST);
			return modelAndView;
		}
		commentService.addComment(trialId, userPrincipal.id(), form.getBody());
		return new ModelAndView("redirect:/trials/" + trialId + "#comments");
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
