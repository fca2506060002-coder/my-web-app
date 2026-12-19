package com.example.my_web_app.service;

import org.springframework.stereotype.Service;

import com.example.my_web_app.model.UserProfile;
import com.example.my_web_app.repository.FollowRepository;
import com.example.my_web_app.repository.TrialRepository;
import com.example.my_web_app.repository.UserRepository;

@Service
public class UserPageService {

	private final UserRepository userRepository;
	private final TrialRepository trialRepository;
	private final FollowRepository followRepository;

	public UserPageService(
			UserRepository userRepository,
			TrialRepository trialRepository,
			FollowRepository followRepository) {
		this.userRepository = userRepository;
		this.trialRepository = trialRepository;
		this.followRepository = followRepository;
	}

	/**
	 * Loads a public user page. viewerId is the logged-in viewer's id, or null for visitors.
	 */
	public UserProfile getUserProfile(long userId, Long viewerId) {
		String username = userRepository.findUsernameById(userId)
				.orElseThrow(UserNotFoundException::new);
		boolean followedByViewer = viewerId != null
				&& viewerId != userId
				&& followRepository.isFollowing(viewerId, userId);
		return new UserProfile(
				userId,
				username,
				followRepository.countFollowing(userId),
				followRepository.countFollowers(userId),
				trialRepository.findTrialsByAuthorId(userId),
				followedByViewer);
	}
}
