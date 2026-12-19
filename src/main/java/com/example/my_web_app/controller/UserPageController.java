package com.example.my_web_app.controller;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.ModelAndView;

import com.example.my_web_app.model.UserProfile;
import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.UserPageService;

@Controller
public class UserPageController {

	private final UserPageService userPageService;
	private final LikeViewSupport likeViewSupport;

	public UserPageController(UserPageService userPageService, LikeViewSupport likeViewSupport) {
		this.userPageService = userPageService;
		this.likeViewSupport = likeViewSupport;
	}

	@GetMapping("/users/{id}")
	public ModelAndView showUserPage(@PathVariable("id") long userId, Authentication authentication) {
		UserPrincipal viewer = likeViewSupport.currentUser(authentication);
		UserProfile profile = userPageService.getUserProfile(userId, viewer == null ? null : viewer.id());

		ModelAndView modelAndView = new ModelAndView("users/show");
		modelAndView.addObject("profile", profile);
		modelAndView.addObject("pageTitle", profile.username());
		modelAndView.addObject("canFollow", viewer != null && viewer.id() != userId);
		likeViewSupport.addLikeState(modelAndView, profile.trials(), viewer);
		return modelAndView;
	}
}
