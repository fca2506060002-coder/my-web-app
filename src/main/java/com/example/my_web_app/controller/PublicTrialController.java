package com.example.my_web_app.controller;

import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import com.example.my_web_app.model.TrialDetail;
import com.example.my_web_app.model.TrialResults;
import com.example.my_web_app.service.TrialQueryService;

@Controller
public class PublicTrialController {

	private static final String NO_VOTES_MESSAGE = "まだ投票がありません";

	private final TrialQueryService trialQueryService;

	public PublicTrialController(TrialQueryService trialQueryService) {
		this.trialQueryService = trialQueryService;
	}

	@GetMapping("/trials/{id}")
	public ModelAndView detail(@PathVariable("id") long trialId, Principal principal) {
		TrialDetail trial = trialQueryService.findPublicTrialDetail(trialId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

		ModelAndView modelAndView = new ModelAndView("trial/detail");
		modelAndView.addObject("trial", trial);
		modelAndView.addObject("pageTitle", trial.title());
		modelAndView.addObject("isAuthenticated", principal != null);
		return modelAndView;
	}

	@GetMapping("/trials/{id}/results")
	public ModelAndView results(@PathVariable("id") long trialId, Principal principal) {
		TrialResults results = trialQueryService.findTrialResults(trialId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		boolean showChart = results.totalVotes() > 0;

		ModelAndView modelAndView = new ModelAndView("trial/results");
		modelAndView.addObject("results", results);
		modelAndView.addObject("showChart", showChart);
		modelAndView.addObject("noVotesMessage", showChart ? "" : NO_VOTES_MESSAGE);
		modelAndView.addObject("pageTitle", "投票結果");
		modelAndView.addObject("isAuthenticated", principal != null);
		return modelAndView;
	}
}
