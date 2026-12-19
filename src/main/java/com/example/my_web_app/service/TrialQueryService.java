package com.example.my_web_app.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.example.my_web_app.model.TrialCategory;
import com.example.my_web_app.model.TrialDetail;
import com.example.my_web_app.model.TrialResults;
import com.example.my_web_app.model.TrialResults.ChoiceResult;
import com.example.my_web_app.repository.TrialRepository;
import com.example.my_web_app.repository.TrialRepository.VoteCounts;

@Service
public class TrialQueryService {

	private final TrialRepository trialRepository;

	public TrialQueryService(TrialRepository trialRepository) {
		this.trialRepository = trialRepository;
	}

	public TrialRepository.TrialPage findNewestTrialsPage(
			OffsetDateTime cursorCreatedAt, Long cursorId, int pageSize) {
		return findNewestTrialsPage(null, cursorCreatedAt, cursorId, pageSize);
	}

	public TrialRepository.TrialPage findNewestTrialsPage(
			TrialCategory category, OffsetDateTime cursorCreatedAt, Long cursorId, int pageSize) {
		return trialRepository.findNewestTrialsPage(category, cursorCreatedAt, cursorId, pageSize);
	}

	public Optional<TrialDetail> findPublicTrialDetail(long trialId) {
		return trialRepository.findTrialDetailById(trialId);
	}

	public boolean isTrialAuthor(long trialId, long userId) {
		return trialRepository.findAuthorIdByTrialId(trialId)
				.filter(authorId -> authorId == userId)
				.isPresent();
	}

	public Optional<TrialResults> findTrialResults(long trialId) {
		if (trialRepository.findTrialDetailById(trialId).isEmpty()) {
			return Optional.empty();
		}

		VoteCounts voteCounts = trialRepository.findVoteCountsByTrialId(trialId);
		long totalVotes = voteCounts.totalVotes();
		return Optional.of(new TrialResults(
				totalVotes,
				createChoiceResult(voteCounts.aBadVotes(), totalVotes),
				createChoiceResult(voteCounts.bBadVotes(), totalVotes),
				createChoiceResult(voteCounts.neitherVotes(), totalVotes)));
	}

	private ChoiceResult createChoiceResult(long voteCount, long totalVotes) {
		if (totalVotes == 0) {
			return new ChoiceResult(voteCount, Optional.empty());
		}
		int percentage = BigDecimal.valueOf(voteCount)
				.multiply(BigDecimal.valueOf(100))
				.divide(BigDecimal.valueOf(totalVotes), 0, RoundingMode.HALF_UP)
				.intValueExact();
		return new ChoiceResult(voteCount, Optional.of(percentage));
	}
}
