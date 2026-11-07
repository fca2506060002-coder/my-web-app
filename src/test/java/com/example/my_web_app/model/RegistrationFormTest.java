package com.example.my_web_app.model;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RegistrationFormTest {

	private static ValidatorFactory validatorFactory;
	private static Validator validator;

	@BeforeAll
	static void setUpValidator() {
		validatorFactory = Validation.buildDefaultValidatorFactory();
		validator = validatorFactory.getValidator();
	}

	@AfterAll
	static void closeValidatorFactory() {
		validatorFactory.close();
	}

	@Test
	void acceptsOneCharacterUsername() {
		assertUsernameValid("a");
	}

	@Test
	void acceptsThirtyCharacterUsername() {
		assertUsernameValid("a".repeat(30));
	}

	@Test
	void rejectsNullUsername() {
		assertUsernameInvalid(null);
	}

	@Test
	void rejectsBlankUsername() {
		assertUsernameInvalid("");
		assertUsernameInvalid(" \t\u3000");
	}

	@Test
	void rejectsUsernameLongerThanThirtyCharacters() {
		assertUsernameInvalid("a".repeat(31));
	}

	@Test
	void acceptsThirtyCharacterUsernameAfterStrippingSurroundingWhitespace() {
		assertUsernameValid(" \t" + "a".repeat(30) + "\u3000 ");
	}

	@Test
	void rejectsUsernameLongerThanThirtyCharactersAfterStrippingSurroundingWhitespace() {
		assertUsernameInvalid(" \t" + "a".repeat(31) + "\u3000 ");
	}

	private void assertUsernameValid(String username) {
		assertThat(validator.validate(formWithUsername(username))).isEmpty();
	}

	private void assertUsernameInvalid(String username) {
		assertThat(validator.validate(formWithUsername(username)))
				.extracting(violation -> violation.getPropertyPath().toString())
				.contains("username");
	}

	private RegistrationForm formWithUsername(String username) {
		RegistrationForm form = new RegistrationForm();
		form.setUsername(username);
		form.setPassword("Passw0rd!");
		return form;
	}
}
