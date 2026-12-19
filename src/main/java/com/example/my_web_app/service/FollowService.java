package com.example.my_web_app.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.my_web_app.repository.FollowRepository;
import com.example.my_web_app.repository.UserRepository;

@Service
public class FollowService {

	private final FollowRepository followRepository;
	private final UserRepository userRepository;

	public FollowService(FollowRepository followRepository, UserRepository userRepository) {
		this.followRepository = followRepository;
		this.userRepository = userRepository;
	}

	/** Follows a user. Following someone already followed is accepted and changes nothing. */
	@Transactional
	public void follow(long followerId, long followedId) {
		requireExistingUser(followedId);
		if (followerId == followedId) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Users cannot follow themselves.");
		}
		followRepository.follow(followerId, followedId);
	}

	/** Unfollows a user. Unfollowing someone not followed is accepted and changes nothing. */
	@Transactional
	public void unfollow(long followerId, long followedId) {
		requireExistingUser(followedId);
		followRepository.unfollow(followerId, followedId);
	}

	private void requireExistingUser(long userId) {
		if (userRepository.findUsernameById(userId).isEmpty()) {
			throw new UserNotFoundException();
		}
	}
}
