package com.example.my_web_app.service;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.my_web_app.repository.LikeRepository;
import com.example.my_web_app.repository.TrialRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LikeServiceTest {

	private static final long AUTHOR_ID = 17L;
	private static final long USER_ID = 23L;
	private static final long TRIAL_ID = 42L;

	@Mock
	private TrialRepository trialRepository;

	@Mock
	private LikeRepository likeRepository;

	private LikeService likeService;

	@BeforeEach
	void setUp() {
		likeService = new LikeService(trialRepository, likeRepository);
	}

	@Test
	void addsAndRemovesLikeByTargetState() {
		when(trialRepository.findAuthorIdByTrialId(TRIAL_ID)).thenReturn(Optional.of(AUTHOR_ID));

		likeService.setLiked(USER_ID, TRIAL_ID, true);
		likeService.setLiked(USER_ID, TRIAL_ID, false);

		verify(likeRepository).addLike(USER_ID, TRIAL_ID);
		verify(likeRepository).removeLike(USER_ID, TRIAL_ID);
	}

	@Test
	void repeatedAddDoesNotReverseOrDuplicateState() {
		when(trialRepository.findAuthorIdByTrialId(TRIAL_ID)).thenReturn(Optional.of(AUTHOR_ID));
		when(likeRepository.addLike(USER_ID, TRIAL_ID)).thenReturn(false);

		likeService.setLiked(USER_ID, TRIAL_ID, true);
		likeService.setLiked(USER_ID, TRIAL_ID, true);

		verify(likeRepository, org.mockito.Mockito.times(2)).addLike(USER_ID, TRIAL_ID);
	}

	@Test
	void repeatedRemoveKeepsLikeRemoved() {
		when(trialRepository.findAuthorIdByTrialId(TRIAL_ID)).thenReturn(Optional.of(AUTHOR_ID));
		when(likeRepository.removeLike(USER_ID, TRIAL_ID)).thenReturn(false);

		likeService.setLiked(USER_ID, TRIAL_ID, false);
		likeService.setLiked(USER_ID, TRIAL_ID, false);

		verify(likeRepository, org.mockito.Mockito.times(2)).removeLike(USER_ID, TRIAL_ID);
	}

	@Test
	void rejectsAuthorsLikeWithoutWritingLikeData() {
		when(trialRepository.findAuthorIdByTrialId(TRIAL_ID)).thenReturn(Optional.of(USER_ID));

		assertThatThrownBy(() -> likeService.setLiked(USER_ID, TRIAL_ID, true))
				.isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
				.extracting("statusCode")
				.isEqualTo(org.springframework.http.HttpStatusCode.valueOf(403));

		verifyNoInteractions(likeRepository);
	}

	@Test
	void returnsUnknownTrialAsNotFoundWithoutWritingLikeData() {
		when(trialRepository.findAuthorIdByTrialId(TRIAL_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> likeService.setLiked(USER_ID, TRIAL_ID, true))
				.isInstanceOf(org.springframework.web.server.ResponseStatusException.class);

		verifyNoInteractions(likeRepository);
	}

	@Test
	void rejectsInvalidIdentifiersWithoutAccessingRepositories() {
		assertThatThrownBy(() -> likeService.setLiked(0L, TRIAL_ID, true))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> likeService.setLiked(USER_ID, -1L, false))
				.isInstanceOf(IllegalArgumentException.class);

		verifyNoInteractions(trialRepository, likeRepository);
	}

	@Test
	void reportsCurrentLikedState() {
		when(likeRepository.exists(USER_ID, TRIAL_ID)).thenReturn(true);

		assertThat(likeService.isLiked(USER_ID, TRIAL_ID)).isTrue();
		verify(likeRepository).exists(USER_ID, TRIAL_ID);
	}
}
