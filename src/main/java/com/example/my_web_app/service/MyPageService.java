package com.example.my_web_app.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.my_web_app.model.MyPage;
import com.example.my_web_app.repository.FollowRepository;
import com.example.my_web_app.repository.TrialRepository;
import com.example.my_web_app.repository.UserRepository;

@Service
public class MyPageService {

	private final UserRepository userRepository;
	private final TrialRepository trialRepository;
	private final FollowRepository followRepository;

	public MyPageService(
			UserRepository userRepository,
			TrialRepository trialRepository,
			FollowRepository followRepository) {
		this.userRepository = userRepository;
		this.trialRepository = trialRepository;
		this.followRepository = followRepository;
	}

	public MyPage getMyPage(long userId) {
		if (userId <= 0) {
			throw new IllegalArgumentException("会員を指定してください。");
		}

		String username = userRepository.findUsernameById(userId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		return new MyPage(
				username,
				trialRepository.findTrialsByAuthorId(userId),
				followRepository.findFollowing(userId),
				followRepository.findFollowers(userId));
	}

	@Transactional
	public void deleteTrial(long userId, long trialId) {
		if (userId <= 0 || trialId <= 0) {
			throw new IllegalArgumentException("会員と裁判を指定してください。");
		}

		long authorId = trialRepository.findAuthorIdByTrialId(trialId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (authorId != userId) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		if (!trialRepository.deleteTrialByIdAndAuthorId(trialId, userId)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
	}
}
