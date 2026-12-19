package com.example.my_web_app.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.example.my_web_app.model.TrialComment;
import com.example.my_web_app.repository.CommentRepository;
import com.example.my_web_app.repository.TrialRepository;

@Service
public class CommentService {

	private final CommentRepository commentRepository;
	private final TrialRepository trialRepository;

	public CommentService(CommentRepository commentRepository, TrialRepository trialRepository) {
		this.commentRepository = commentRepository;
		this.trialRepository = trialRepository;
	}

	public List<TrialComment> findByTrialId(long trialId) {
		return commentRepository.findByTrialId(trialId);
	}

	/**
	 * Saves a comment. Trials whose author turned comments off reject every comment here,
	 * including requests that bypass the detail page.
	 */
	public void addComment(long trialId, long authorId, String body) {
		boolean allowComments = trialRepository.findAllowCommentsById(trialId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (!allowComments) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		commentRepository.save(trialId, authorId, body.strip());
	}
}
