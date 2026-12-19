package com.example.my_web_app.controller;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

import com.example.my_web_app.model.TrialSummary;
import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.LikeService;

/**
 * Builds the model values the shared trial list fragment needs for its like buttons
 * (isAuthenticated and likedTrialIds), so every page that shows trial cards behaves the same.
 */
@Component
public class LikeViewSupport {

	private final LikeService likeService;

	public LikeViewSupport(LikeService likeService) {
		this.likeService = likeService;
	}

	public UserPrincipal currentUser(Authentication authentication) {
		if (authentication == null
				|| !authentication.isAuthenticated()
				|| authentication instanceof AnonymousAuthenticationToken
				|| !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
			return null;
		}
		return principal;
	}

	public void addLikeState(ModelAndView modelAndView, List<TrialSummary> trials, UserPrincipal user) {
		modelAndView.addObject("isAuthenticated", user != null);
		Set<Long> likedTrialIds = user == null ? Set.of() : trials.stream()
				.filter(trial -> likeService.isLiked(user.id(), trial.id()))
				.map(TrialSummary::id)
				.collect(Collectors.toSet());
		modelAndView.addObject("likedTrialIds", likedTrialIds);
	}
}
