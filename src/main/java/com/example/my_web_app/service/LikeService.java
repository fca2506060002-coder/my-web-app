package com.example.my_web_app.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.example.my_web_app.repository.LikeRepository;
import com.example.my_web_app.repository.TrialRepository;

@Service
public class LikeService {

	private final TrialRepository trialRepository;
	private final LikeRepository likeRepository;

	public LikeService(TrialRepository trialRepository, LikeRepository likeRepository) {
		this.trialRepository = trialRepository;
		this.likeRepository = likeRepository;
	}

	public void setLiked(long userId, long trialId, boolean liked) {
		if (userId <= 0 || trialId <= 0) {
			throw new IllegalArgumentException("利用者と裁判を指定してください。");
		}

		long authorId = trialRepository.findAuthorIdByTrialId(trialId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (userId == authorId) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}

		if (liked) {
			likeRepository.addLike(userId, trialId);
		} else {
			likeRepository.removeLike(userId, trialId);
		}
	}

	public boolean isLiked(long userId, long trialId) {
		return likeRepository.exists(userId, trialId);
	}
}
