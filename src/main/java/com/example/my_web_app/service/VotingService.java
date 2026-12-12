package com.example.my_web_app.service;

import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.example.my_web_app.repository.TrialRepository;
import com.example.my_web_app.repository.VoteRepository;

@Service
public class VotingService {

	private static final Set<String> VALID_CHOICES = Set.of("A_BAD", "B_BAD", "NEITHER");

	private final TrialRepository trialRepository;
	private final VoteRepository voteRepository;

	public VotingService(TrialRepository trialRepository, VoteRepository voteRepository) {
		this.trialRepository = trialRepository;
		this.voteRepository = voteRepository;
	}

	public void vote(long userId, long trialId, String choice) {
		if (userId <= 0 || trialId <= 0) {
			throw new IllegalArgumentException("投票者と裁判を指定してください。");
		}
		if (choice == null || !VALID_CHOICES.contains(choice)) {
			throw new IllegalArgumentException("選択肢が正しくありません。");
		}

		long authorId = trialRepository.findAuthorIdByTrialId(trialId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (userId == authorId) {
			throw new AuthorVoteForbiddenException();
		}

		voteRepository.upsertVote(userId, trialId, choice);
	}
}
