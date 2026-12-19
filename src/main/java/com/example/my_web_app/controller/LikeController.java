package com.example.my_web_app.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.server.ResponseStatusException;

import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.LikeService;

@Controller
public class LikeController {

	private final LikeService likeService;

	public LikeController(LikeService likeService) {
		this.likeService = likeService;
	}

	@PostMapping("/trials/{id}/like")
	public Object setLiked(
			@PathVariable("id") long trialId,
			@RequestParam("liked") boolean liked,
			@RequestParam(name = "returnTo", defaultValue = "") String returnTo,
			@RequestHeader(name = "X-Requested-With", required = false) String requestedWith,
			@AuthenticationPrincipal UserPrincipal userPrincipal) {
		if (userPrincipal == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		}

		try {
			likeService.setLiked(userPrincipal.id(), trialId, liked);
		} catch (IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid like state.", exception);
		}

		if ("XMLHttpRequest".equalsIgnoreCase(requestedWith)) {
			return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
					.body(java.util.Map.of("liked", liked));
		}
		return isHomeReturn(returnTo) ? "redirect:" + returnTo : "redirect:/trials/" + trialId;
	}

	// Only allow returning to the home feed (optionally focused on a like button); never an arbitrary URL.
	private static boolean isHomeReturn(String returnTo) {
		return returnTo.matches("/(\\?focus=like-[1-9]\\d{0,18})?");
	}
}
