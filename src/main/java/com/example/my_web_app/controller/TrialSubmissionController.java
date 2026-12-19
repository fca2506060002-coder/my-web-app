package com.example.my_web_app.controller;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;

import com.example.my_web_app.model.TrialCategory;
import com.example.my_web_app.model.TrialSubmissionForm;
import com.example.my_web_app.service.DatabaseUserDetailsService.UserPrincipal;
import com.example.my_web_app.service.TrialSubmissionService;

@Controller
public class TrialSubmissionController {

	private static final String TRIAL_SUBMISSION_FORM_ATTRIBUTE = "trialSubmissionForm";

	private final TrialSubmissionService trialSubmissionService;

	public TrialSubmissionController(TrialSubmissionService trialSubmissionService) {
		this.trialSubmissionService = trialSubmissionService;
	}

	@GetMapping("/trials/new")
	public String newTrialForm(Model model, Authentication authentication) {
		model.addAttribute(TRIAL_SUBMISSION_FORM_ATTRIBUTE, new TrialSubmissionForm());
		addPageAttributes(model, authentication);
		return "trial/new";
	}

	@PostMapping("/trials")
	public String submitTrial(
			@Valid @ModelAttribute(TRIAL_SUBMISSION_FORM_ATTRIBUTE) TrialSubmissionForm form,
			BindingResult bindingResult,
			Model model,
			Authentication authentication) {
		rejectUnknownCategory(form, bindingResult);
		if (bindingResult.hasErrors()) {
			addPageAttributes(model, authentication);
			return "trial/new";
		}

		long authorId = authenticatedUserId(authentication);
		long trialId = trialSubmissionService.submitTrial(authorId, form);
		return "redirect:/trials/" + trialId;
	}

	// @NotBlank already reports a missing category; this catches values outside the fixed list.
	private void rejectUnknownCategory(TrialSubmissionForm form, BindingResult bindingResult) {
		if (!bindingResult.hasFieldErrors("category")
				&& TrialCategory.fromCode(form.getCategory()).isEmpty()) {
			bindingResult.rejectValue(
					"category", "invalid", TrialSubmissionService.CATEGORY_REQUIRED_MESSAGE);
		}
	}

	private void addPageAttributes(Model model, Authentication authentication) {
		model.addAttribute("pageTitle", "裁判を投稿");
		model.addAttribute("categories", TrialCategory.values());
		model.addAttribute("isAuthenticated", isAuthenticated(authentication));
	}

	private long authenticatedUserId(Authentication authentication) {
		if (!isAuthenticated(authentication)
				|| !(authentication.getPrincipal() instanceof UserPrincipal userPrincipal)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		}
		return userPrincipal.id();
	}

	private boolean isAuthenticated(Authentication authentication) {
		return authentication != null && authentication.isAuthenticated()
				&& !(authentication instanceof AnonymousAuthenticationToken);
	}
}
