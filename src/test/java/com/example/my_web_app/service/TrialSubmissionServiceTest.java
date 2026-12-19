package com.example.my_web_app.service;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import jakarta.validation.Validation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Answers;
import org.mockito.invocation.Invocation;

import com.example.my_web_app.model.TrialSubmissionForm;
import com.example.my_web_app.model.TrialCategory;
import com.example.my_web_app.repository.TrialRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.verifyNoInteractions;

class TrialSubmissionServiceTest {

	private static final long AUTHOR_ID = 17L;

	private TrialRepository trialRepository;

	private TrialSubmissionService trialSubmissionService;

	@BeforeEach
	void setUp() {
		AtomicLong nextTrialId = new AtomicLong(42L);
		trialRepository = mock(TrialRepository.class, invocation -> {
			if (invocation.getMethod().getReturnType() == long.class) {
				return nextTrialId.getAndIncrement();
			}
			return Answers.RETURNS_DEFAULTS.answer(invocation);
		});
		trialSubmissionService = new TrialSubmissionService(trialRepository);
	}

	@ParameterizedTest
	@MethodSource("validLengthBoundaries")
	void acceptsMinimumAndMaximumTextLengths(
			String title, String situation, String claimA, String claimB) {
		TrialSubmissionForm form = form(title, situation, claimA, claimB);

		assertThat(trialSubmissionService.submitTrial(AUTHOR_ID, form)).isEqualTo(42L);

		assertRepositoryReceived(AUTHOR_ID, title, situation, claimA, claimB);
	}

	private static Stream<Arguments> validLengthBoundaries() {
		return Stream.of(
				Arguments.of("t", "situation", "claim A", "claim B"),
				Arguments.of("t".repeat(100), "situation", "claim A", "claim B"),
				Arguments.of("title", "s", "claim A", "claim B"),
				Arguments.of("title", "s".repeat(1000), "claim A", "claim B"),
				Arguments.of("title", "situation", "a", "claim B"),
				Arguments.of("title", "situation", "a".repeat(500), "claim B"),
				Arguments.of("title", "situation", "claim A", "b"),
				Arguments.of("title", "situation", "claim A", "b".repeat(500)),
				Arguments.of("😀".repeat(100), "😀".repeat(1000), "😀".repeat(500), "😀".repeat(500)));
	}

	@ParameterizedTest
	@MethodSource("requiredFields")
	void rejectsMissingRequiredFieldsWithoutSaving(String field) {
		assertInvalidFormWithoutSaving(formWithInvalidField(field, null));
	}

	@ParameterizedTest
	@MethodSource("requiredFields")
	void rejectsWhitespaceOnlyFieldsWithoutSaving(String field) {
		assertInvalidFormWithoutSaving(formWithInvalidField(field, " \t\u3000 "));
	}

	private static Stream<Arguments> requiredFields() {
		return Stream.of("title", "situation", "claimA", "claimB")
				.map(Arguments::of);
	}

	@ParameterizedTest
	@MethodSource("oversizedFields")
	void rejectsFieldsAboveTheirMaximumLengthWithoutSaving(
			String field, String oversizedValue) {
		assertInvalidFormWithoutSaving(formWithInvalidField(field, oversizedValue));
	}

	private static Stream<Arguments> oversizedFields() {
		return Stream.of(
				Arguments.of("title", "t".repeat(101)),
				Arguments.of("situation", "s".repeat(1001)),
				Arguments.of("claimA", "a".repeat(501)),
				Arguments.of("claimB", "b".repeat(501)));
	}

	@Test
	void rejectsMultipleInvalidFieldsWithoutSaving() {
		assertInvalidFormWithoutSaving(form(null, " \t", "a".repeat(501), "claim B"));
	}

	@Test
	void formValidationCountsUnicodeCodePointsRatherThanUtf16Units() {
		var form = form(
				"😀".repeat(100),
				"😀".repeat(1000),
				"😀".repeat(500),
				"😀".repeat(500));

		try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
			var validator = validatorFactory.getValidator();
			assertThat(validator.validate(form)).isEmpty();

			form.setTitle("😀".repeat(101));
			assertThat(validator.validate(form))
					.extracting(violation -> violation.getPropertyPath().toString())
					.contains("title");
		}
	}

	@Test
	void repeatedSubmissionsCreateSeparateTrialsRatherThanEditingAnExistingTrial() {
		TrialSubmissionForm form = form("title", "situation", "claim A", "claim B");

		assertThat(trialSubmissionService.submitTrial(AUTHOR_ID, form)).isEqualTo(42L);
		assertThat(trialSubmissionService.submitTrial(AUTHOR_ID, form)).isEqualTo(43L);

		assertThat(mockingDetails(trialRepository).getInvocations()).hasSize(2);
		assertRepositoryArguments(0, AUTHOR_ID, "title", "situation", "claim A", "claim B");
		assertRepositoryArguments(1, AUTHOR_ID, "title", "situation", "claim A", "claim B");
	}

	private void assertInvalidFormWithoutSaving(TrialSubmissionForm form) {
		assertThatThrownBy(() -> trialSubmissionService.submitTrial(AUTHOR_ID, form))
				.isInstanceOf(IllegalArgumentException.class);

		verifyNoInteractions(trialRepository);
	}

	private void assertRepositoryReceived(
			long authorId, String title, String situation, String claimA, String claimB) {
		assertThat(mockingDetails(trialRepository).getInvocations()).hasSize(1);
		assertRepositoryArguments(0, authorId, title, situation, claimA, claimB);
	}

	private void assertRepositoryArguments(
			int invocationIndex,
			long authorId,
			String title,
			String situation,
			String claimA,
			String claimB) {
		var invocations = new ArrayList<>(mockingDetails(trialRepository).getInvocations());
		Invocation invocation = invocations.get(invocationIndex);
		assertThat(invocation.getArguments())
				.containsExactly(authorId, title, situation, claimA, claimB, TrialCategory.OTHER, true);
	}

	@Test
	void savesChosenCategoryAndCommentSetting() {
		TrialSubmissionForm form = form("title", "situation", "claim A", "claim B");
		form.setCategory("CHEATING");
		form.setAllowComments(false);

		trialSubmissionService.submitTrial(AUTHOR_ID, form);

		Invocation invocation = mockingDetails(trialRepository).getInvocations().iterator().next();
		assertThat(invocation.getArguments())
				.containsExactly(AUTHOR_ID, "title", "situation", "claim A", "claim B",
						TrialCategory.CHEATING, false);
	}

	@Test
	void newFormAcceptsCommentsByDefault() {
		assertThat(new TrialSubmissionForm().isAllowComments()).isTrue();
	}

	@Test
	void rejectsMissingOrUnknownCategoryWithoutSaving() {
		TrialSubmissionForm missing = form("title", "situation", "claim A", "claim B");
		missing.setCategory(null);
		TrialSubmissionForm unknown = form("title", "situation", "claim A", "claim B");
		unknown.setCategory("XXX");

		assertThatThrownBy(() -> trialSubmissionService.submitTrial(AUTHOR_ID, missing))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("カテゴリを選んでください");
		assertThatThrownBy(() -> trialSubmissionService.submitTrial(AUTHOR_ID, unknown))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("カテゴリを選んでください");
		verifyNoInteractions(trialRepository);
	}

	private static TrialSubmissionForm form(
			String title, String situation, String claimA, String claimB) {
		TrialSubmissionForm form = new TrialSubmissionForm();
		form.setTitle(title);
		form.setSituation(situation);
		form.setClaimA(claimA);
		form.setCategory("OTHER");
		form.setClaimB(claimB);
		return form;
	}

	private static TrialSubmissionForm formWithInvalidField(String field, String value) {
		return switch (field) {
			case "title" -> form(value, "situation", "claim A", "claim B");
			case "situation" -> form("title", value, "claim A", "claim B");
			case "claimA" -> form("title", "situation", value, "claim B");
			case "claimB" -> form("title", "situation", "claim A", value);
			default -> throw new IllegalArgumentException("Unknown test field: " + field);
		};
	}
}
