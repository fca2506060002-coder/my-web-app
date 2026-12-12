package com.example.my_web_app.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.example.my_web_app.model.TrialComment;
import com.example.my_web_app.repository.CommentRepository;

@Service
public class CommentService {

	private final CommentRepository commentRepository;

	public CommentService(CommentRepository commentRepository) {
		this.commentRepository = commentRepository;
	}

	public List<TrialComment> findByTrialId(long trialId) {
		return commentRepository.findByTrialId(trialId);
	}

	public void addComment(long trialId, long authorId, String body) {
		commentRepository.save(trialId, authorId, body.strip());
	}
}
