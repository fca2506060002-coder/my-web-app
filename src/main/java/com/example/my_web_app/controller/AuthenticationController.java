package com.example.my_web_app.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.my_web_app.model.RegistrationForm;
import com.example.my_web_app.service.RegistrationService;

@Controller
public class AuthenticationController {

	private final RegistrationService registrationService;
	private final AuthenticationManager authenticationManager;
	private final SecurityContextRepository securityContextRepository =
			new HttpSessionSecurityContextRepository();
	private final SessionAuthenticationStrategy sessionAuthenticationStrategy =
			new ChangeSessionIdAuthenticationStrategy();
	private final CsrfAuthenticationStrategy csrfAuthenticationStrategy =
			new CsrfAuthenticationStrategy(new HttpSessionCsrfTokenRepository());

	public AuthenticationController(
			RegistrationService registrationService,
			AuthenticationConfiguration authenticationConfiguration) throws Exception {
		this.registrationService = registrationService;
		this.authenticationManager = authenticationConfiguration.getAuthenticationManager();
	}

	@GetMapping("/register")
	public String registerForm(Model model, Authentication authentication) {
		model.addAttribute("registrationForm", new RegistrationForm());
		model.addAttribute("pageTitle", "会員登録");
		model.addAttribute("isAuthenticated", isAuthenticated(authentication));
		return "auth/register";
	}

	@PostMapping("/register")
	public String register(
			@Valid @ModelAttribute("registrationForm") RegistrationForm form,
			BindingResult bindingResult,
			Model model,
			Authentication currentAuthentication,
			HttpServletRequest request,
			HttpServletResponse response) {
		if (bindingResult.hasErrors()) {
			return registerFormWithErrors(model, currentAuthentication);
		}

		try {
			registrationService.register(form.getUsername(), form.getPassword());
		} catch (IllegalArgumentException exception) {
			bindingResult.rejectValue("username", "duplicate", exception.getMessage());
			return registerFormWithErrors(model, currentAuthentication);
		}

		authenticateNewUser(form, request, response);
		return "redirect:/";
	}

	@GetMapping("/login")
	public String loginForm(
			@RequestParam(name = "error", required = false) String error,
			Model model,
			Authentication authentication) {
		model.addAttribute("pageTitle", "ログイン");
		model.addAttribute("isAuthenticated", isAuthenticated(authentication));
		model.addAttribute("loginError", error != null);
		return "auth/login";
	}

	private String registerFormWithErrors(Model model, Authentication authentication) {
		model.addAttribute("pageTitle", "会員登録");
		model.addAttribute("isAuthenticated", isAuthenticated(authentication));
		return "auth/register";
	}

	private void authenticateNewUser(
			RegistrationForm form,
			HttpServletRequest request,
			HttpServletResponse response) {
		Authentication authentication = authenticationManager.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated(
						form.getUsername(), form.getPassword()));
		sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
		csrfAuthenticationStrategy.onAuthentication(authentication, request, response);

		SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
		securityContext.setAuthentication(authentication);
		SecurityContextHolder.setContext(securityContext);
		securityContextRepository.saveContext(securityContext, request, response);
	}

	private boolean isAuthenticated(Authentication authentication) {
		return authentication != null && authentication.isAuthenticated()
				&& !(authentication instanceof AnonymousAuthenticationToken);
	}
}
