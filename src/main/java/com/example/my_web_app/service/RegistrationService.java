package com.example.my_web_app.service;

import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.my_web_app.repository.UserRepository;

@Service
public class RegistrationService {

	private static final int MIN_USERNAME_LENGTH = 1;
	private static final int MAX_USERNAME_LENGTH = 30;
	private static final int MIN_PASSWORD_LENGTH = 8;
	private static final int MAX_PASSWORD_LENGTH = 128;

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	public RegistrationService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional
	public void register(String suppliedUsername, String rawPassword) {
		String username = normalizeDisplayUsername(suppliedUsername);
		validatePassword(rawPassword);

		String normalizedUsername = username.toLowerCase(Locale.ROOT);
		validateUsernameLength(normalizedUsername);
		if (userRepository.existsByUsernameNormalized(normalizedUsername)) {
			throw duplicateUsernameException();
		}

		String passwordHash = passwordEncoder.encode(rawPassword);
		userRepository.save(username, normalizedUsername, passwordHash);
	}

	private String normalizeDisplayUsername(String suppliedUsername) {
		if (suppliedUsername == null) {
			throw invalidUsernameException();
		}

		String username = suppliedUsername.strip();
		validateUsernameLength(username);
		return username;
	}

	private void validateUsernameLength(String username) {
		int length = Character.codePointCount(username, 0, username.length());
		if (length < MIN_USERNAME_LENGTH || length > MAX_USERNAME_LENGTH) {
			throw invalidUsernameException();
		}
	}

	private void validatePassword(String rawPassword) {
		if (rawPassword == null) {
			throw invalidPasswordException();
		}

		int length = Character.codePointCount(rawPassword, 0, rawPassword.length());
		if (length < MIN_PASSWORD_LENGTH || length > MAX_PASSWORD_LENGTH) {
			throw invalidPasswordException();
		}
	}

	private IllegalArgumentException invalidUsernameException() {
		return new IllegalArgumentException("ユーザー名は1〜30文字で入力してください。");
	}

	private IllegalArgumentException invalidPasswordException() {
		return new IllegalArgumentException("パスワードは8〜128文字で入力してください。");
	}

	private IllegalArgumentException duplicateUsernameException() {
		return new IllegalArgumentException("このユーザー名は既に使われています。");
	}
}
