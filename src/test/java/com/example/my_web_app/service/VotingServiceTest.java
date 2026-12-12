package com.example.my_web_app.service;

import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.my_web_app.repository.TrialRepository;
import com.example.my_web_app.repository.VoteRepository;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VotingServiceTest {

	private static final long AUTHOR_ID = 17L;
	private static final long VOTER_ID = 23L;
	private static final long TRIAL_ID = 42L;

	@Mock
	private TrialRepository trialRepository;

	@Mock
	private VoteRepository voteRepository;

	private VotingService votingService;

	@BeforeEach
	void setUp() {
		votingService = new VotingService(trialRepository, voteRepository);
	}

	@ParameterizedTest
	@MethodSource("validChoices")
	void acceptsEachDefinedChoice(String choice) {
		stubTrialAuthor(AUTHOR_ID);

		votingService.vote(VOTER_ID, TRIAL_ID, choice);

		verify(voteRepository).upsertVote(VOTER_ID, TRIAL_ID, choice);
	}

	private static Stream<Arguments> validChoices() {
		return Stream.of("A_BAD", "B_BAD", "NEITHER").map(Arguments::of);
	}

	@Test
	void changesTheExistingVoteWhenTheSameUserVotesAgain() {
		stubTrialAuthor(AUTHOR_ID);

		votingService.vote(VOTER_ID, TRIAL_ID, "A_BAD");
		votingService.vote(VOTER_ID, TRIAL_ID, "B_BAD");

		verify(voteRepository).upsertVote(VOTER_ID, TRIAL_ID, "A_BAD");
		verify(voteRepository).upsertVote(VOTER_ID, TRIAL_ID, "B_BAD");
	}

	@Test
	void rejectsAuthorsVoteWithoutWritingVoteData() {
		when(trialRepository.findAuthorIdByTrialId(TRIAL_ID)).thenReturn(Optional.of(VOTER_ID));

		assertThatThrownBy(() -> votingService.vote(VOTER_ID, TRIAL_ID, "A_BAD"))
				.isInstanceOf(IllegalArgumentException.class);

		verifyNoInteractions(voteRepository);
	}

	@ParameterizedTest
	@MethodSource("invalidChoices")
	void rejectsUnknownOrNullChoiceWithoutWritingVoteData(String choice) {
		assertThatThrownBy(() -> votingService.vote(VOTER_ID, TRIAL_ID, choice))
				.isInstanceOf(IllegalArgumentException.class);

		verifyNoInteractions(trialRepository, voteRepository);
	}

	private static Stream<Arguments> invalidChoices() {
		return Stream.of(
				Arguments.of("UNKNOWN"),
				Arguments.of("a_bad"),
				Arguments.of(""),
				Arguments.of((String) null));
	}

	@ParameterizedTest
	@MethodSource("invalidIdentifiers")
	void rejectsInvalidUserOrTrialIdWithoutAccessingRepositories(long userId, long trialId) {
		assertThatThrownBy(() -> votingService.vote(userId, trialId, "A_BAD"))
				.isInstanceOf(IllegalArgumentException.class);

		verifyNoInteractions(trialRepository, voteRepository);
	}

	private static Stream<Arguments> invalidIdentifiers() {
		return Stream.of(
				Arguments.of(0L, TRIAL_ID),
				Arguments.of(-1L, TRIAL_ID),
				Arguments.of(VOTER_ID, 0L),
				Arguments.of(VOTER_ID, -1L));
	}

	private void stubTrialAuthor(long trialAuthorId) {
		when(trialRepository.findAuthorIdByTrialId(TRIAL_ID)).thenReturn(Optional.of(trialAuthorId));
	}
}
