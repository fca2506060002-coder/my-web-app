package com.example.my_web_app.model;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TrialSubmissionFormTest {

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
	void acceptsMaximumLengthsAfterStrippingSurroundingWhitespace() {
		TrialSubmissionForm form = new TrialSubmissionForm();
		form.setTitle(" " + "t".repeat(100) + " ");
		form.setSituation("\t" + "s".repeat(1000) + "\u3000");
		form.setClaimA(" " + "a".repeat(500) + " ");
		form.setCategory("OTHER");
		form.setClaimB("\t" + "b".repeat(500) + " ");

		assertThat(validator.validate(form)).isEmpty();
	}

	@Test
	void rejectsFieldsThatExceedMaximumLengthAfterStrippingSurroundingWhitespace() {
		TrialSubmissionForm form = new TrialSubmissionForm();
		form.setTitle(" " + "t".repeat(101) + " ");
		form.setSituation(" " + "s".repeat(1001) + " ");
		form.setClaimA(" " + "a".repeat(501) + " ");
		form.setCategory("OTHER");
		form.setClaimB(" " + "b".repeat(501) + " ");

		assertThat(validator.validate(form))
				.extracting(violation -> violation.getPropertyPath().toString())
				.contains("title", "situation", "claimA", "claimB");
	}
}
