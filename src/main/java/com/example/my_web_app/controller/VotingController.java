package com.example.my_web_app.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import com.example.my_web_app.service.AuthorVoteForbiddenException;
import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.VotingService;

@Controller
public class VotingController {

	private final VotingService votingService;

	public VotingController(VotingService votingService) {
		this.votingService = votingService;
	}

	@PostMapping("/trials/{id}/vote")
	public String vote(
			@PathVariable("id") long trialId,
			@RequestParam("choice") String choice,
			@AuthenticationPrincipal UserPrincipal userPrincipal) {
		if (userPrincipal == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		}

		try {
			votingService.vote(userPrincipal.id(), trialId, choice);
		} catch (AuthorVoteForbiddenException exception) {
			throw exception;
		} catch (IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid vote choice.", exception);
		}

		return "redirect:/trials/" + trialId + "/results";
	}
}
