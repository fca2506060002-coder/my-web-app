package com.example.my_web_app.service;

import java.util.Locale;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.example.my_web_app.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

	private static final String VALID_PASSWORD = "Passw0rd!";
	private static final String ENCODED_PASSWORD = "encoded-password-hash";

	@Mock
	private UserRepository userRepository;

	@Mock
	private PasswordEncoder passwordEncoder;

	private RegistrationService registrationService;

	@BeforeEach
	void setUp() {
		registrationService = new RegistrationService(userRepository, passwordEncoder);
	}

	@Test
	void registersOneCharacterUsername() {
		assertRegistrationSucceeds("a", "a", "a", VALID_PASSWORD);
	}

	@Test
	void registersThirtyCharacterUsername() {
		String username = "u".repeat(30);

		assertRegistrationSucceeds(username, username, username, VALID_PASSWORD);
	}

	@Test
	void registersTypicalUsername() {
		assertRegistrationSucceeds("Alice", "Alice", "alice", VALID_PASSWORD);
	}

	@Test
	@ResourceLock(Resources.LOCALE)
	void normalizesUsernameIndependentOfDefaultLocale() {
		var originalLocale = Locale.getDefault();
		try {
			Locale.setDefault(Locale.forLanguageTag("tr-TR"));
			assertRegistrationSucceeds("I", "I", "i", VALID_PASSWORD);
		} finally {
			Locale.setDefault(originalLocale);
		}
	}

	@Test
	void trimsUsernameBeforeApplyingLengthBoundaries() {
		String username = " " + "a".repeat(30) + " ";
		String trimmedUsername = "a".repeat(30);

		assertRegistrationSucceeds(username, trimmedUsername, trimmedUsername, VALID_PASSWORD);
	}

	@ParameterizedTest
	@MethodSource("invalidUsernames")
	void rejectsInvalidUsernamesWithoutSaving(String username) {
		assertRegistrationIsRejectedWithoutSaving(username, VALID_PASSWORD);
	}

	private static Stream<Arguments> invalidUsernames() {
		return Stream.of(
				Arguments.of((String) null),
				Arguments.of(""),
				Arguments.of("   "),
				Arguments.of("\u3000\u3000"),
				Arguments.of("\t \n"),
				Arguments.of("a".repeat(31)),
				Arguments.of(" " + "a".repeat(31) + " "));
	}

	@ParameterizedTest
	@MethodSource("normalizedDuplicateUsernames")
	void rejectsUsernameVariantsThatNormalizeToExistingAlice(String username) {
		when(userRepository.existsByUsernameNormalized("alice")).thenReturn(true);

		assertThatThrownBy(() -> registrationService.register(username, VALID_PASSWORD))
				.isInstanceOf(IllegalArgumentException.class);

		verify(userRepository).existsByUsernameNormalized("alice");
		verify(userRepository, never()).save(any(), any(), any());
	}

	private static Stream<Arguments> normalizedDuplicateUsernames() {
		return Stream.of("Alice", "alice", "ALICE", " Alice ", "alice ")
				.map(Arguments::of);
	}

	@Test
	void registersUsernameThatDoesNotAlreadyExist() {
		assertRegistrationSucceeds("Bob", "Bob", "bob", VALID_PASSWORD);
	}

	@Test
	void registersEightCharacterPassword() {
		assertRegistrationSucceeds("user8", "user8", "user8", "12345678");
	}

	@Test
	void registersOneHundredTwentyEightCharacterPassword() {
		assertRegistrationSucceeds("user128", "user128", "user128", "p".repeat(128));
	}

	@Test
	void registersTypicalPassword() {
		assertRegistrationSucceeds("user-pass", "user-pass", "user-pass", VALID_PASSWORD);
	}

	@Test
	void preservesPasswordWhitespace() {
		String password = " abcdef ";

		assertRegistrationSucceeds("user-space", "user-space", "user-space", password);
	}

	@ParameterizedTest
	@MethodSource("invalidPasswords")
	void rejectsInvalidPasswordsWithoutSaving(String password) {
		assertRegistrationIsRejectedWithoutSaving("valid-user", password);
	}

	private static Stream<Arguments> invalidPasswords() {
		return Stream.of(
				Arguments.of((String) null),
				Arguments.of(""),
				Arguments.of("1234567"),
				Arguments.of("p".repeat(129)));
	}

	private void assertRegistrationSucceeds(
			String suppliedUsername,
			String storedUsername,
			String normalizedUsername,
			String rawPassword) {
		when(userRepository.existsByUsernameNormalized(normalizedUsername)).thenReturn(false);
		when(passwordEncoder.encode(rawPassword)).thenReturn(ENCODED_PASSWORD);

		registrationService.register(suppliedUsername, rawPassword);

		verify(userRepository).existsByUsernameNormalized(normalizedUsername);
		verify(passwordEncoder).encode(rawPassword);
		verify(userRepository).save(storedUsername, normalizedUsername, ENCODED_PASSWORD);
		verify(userRepository, never()).save(storedUsername, normalizedUsername, rawPassword);
	}

	private void assertRegistrationIsRejectedWithoutSaving(String username, String password) {
		assertThatThrownBy(() -> registrationService.register(username, password))
				.isInstanceOf(IllegalArgumentException.class);

		verify(userRepository, never()).save(any(), any(), any());
	}
}
