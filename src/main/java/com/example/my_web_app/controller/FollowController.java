package com.example.my_web_app.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;

import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.FollowService;

/**
 * Follow and unfollow are plain form posts that redirect back to the user page
 * (Post/Redirect/Get), so reloading the page never submits them twice.
 */
@Controller
public class FollowController {

	private final FollowService followService;

	public FollowController(FollowService followService) {
		this.followService = followService;
	}

	@PostMapping("/users/{id}/follow")
	public String follow(
			@PathVariable("id") long userId,
			@AuthenticationPrincipal UserPrincipal userPrincipal) {
		followService.follow(requireUser(userPrincipal).id(), userId);
		return "redirect:/users/" + userId;
	}

	@PostMapping("/users/{id}/unfollow")
	public String unfollow(
			@PathVariable("id") long userId,
			@AuthenticationPrincipal UserPrincipal userPrincipal) {
		followService.unfollow(requireUser(userPrincipal).id(), userId);
		return "redirect:/users/" + userId;
	}

	private UserPrincipal requireUser(UserPrincipal userPrincipal) {
		if (userPrincipal == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		}
		return userPrincipal;
	}
}
