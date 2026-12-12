package com.example.my_web_app.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.MyPageService;

@Controller
public class MyPageController {

	private final MyPageService myPageService;

	public MyPageController(MyPageService myPageService) {
		this.myPageService = myPageService;
	}

	@GetMapping("/me")
	public ModelAndView showMyPage(@AuthenticationPrincipal UserPrincipal userPrincipal) {
		ModelAndView modelAndView = new ModelAndView("me/index");
		modelAndView.addObject("myPage", myPageService.getMyPage(userPrincipal.id()));
		modelAndView.addObject("isAuthenticated", true);
		modelAndView.addObject("pageTitle", "マイページ");
		return modelAndView;
	}

	@PostMapping("/trials/{id}/delete")
	public String deleteTrial(
			@PathVariable("id") long trialId,
			@AuthenticationPrincipal UserPrincipal userPrincipal) {
		if (userPrincipal == null) {
			throw new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED);
		}
		myPageService.deleteTrial(userPrincipal.id(), trialId);
		return "redirect:/me";
	}
}
