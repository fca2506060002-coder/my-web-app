package com.example.my_web_app.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.example.my_web_app.model.BalanceVerdict;
import com.example.my_web_app.model.BalanceView;
import com.example.my_web_app.model.TrialCategory;
import com.example.my_web_app.model.TrialDetail;
import com.example.my_web_app.model.TrialResults;
import com.example.my_web_app.model.TrialResults.ChoiceResult;
import com.example.my_web_app.repository.TrialRepository;
import com.example.my_web_app.repository.TrialRepository.VoteCounts;
import com.example.my_web_app.repository.VoteRepository;

@Service
public class TrialQueryService {

	private final TrialRepository trialRepository;
	private final VoteRepository voteRepository;
	private final BalanceVerdictCalculator balanceVerdictCalculator;

	public TrialQueryService(
			TrialRepository trialRepository,
			VoteRepository voteRepository,
			BalanceVerdictCalculator balanceVerdictCalculator) {
		this.trialRepository = trialRepository;
		this.voteRepository = voteRepository;
		this.balanceVerdictCalculator = balanceVerdictCalculator;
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

	/**
	 * Builds the balance scale for one viewer (spec 003, research.md R8).
	 * viewerId is the logged-in viewer's id, or null for a visitor. Returns empty for an unknown trial.
	 */
	public Optional<BalanceView> findBalanceView(long trialId, Long viewerId) {
		Optional<TrialResults> foundResults = findTrialResults(trialId);
		if (foundResults.isEmpty()) {
			return Optional.empty();
		}
		TrialResults results = foundResults.get();

		boolean loggedIn = viewerId != null;
		boolean isAuthor = loggedIn && isTrialAuthor(trialId, viewerId);
		Optional<String> myChoice = loggedIn
				? voteRepository.findChoice(viewerId, trialId)
				: Optional.empty();
		boolean canVote = loggedIn && !isAuthor;
		boolean showResults = !loggedIn || isAuthor || myChoice.isPresent();

		long aBad = results.aBad().voteCount();
		long bBad = results.bBad().voteCount();
		long neither = results.neither().voteCount();
		BalanceVerdict verdict = showResults
				? balanceVerdictCalculator.verdict(aBad, bBad, neither)
				: BalanceVerdict.NONE;
		double tiltDegrees = showResults
				? balanceVerdictCalculator.tiltDegrees(aBad, bBad, neither)
				: 0.0;

		return Optional.of(new BalanceView(
				trialId, results, verdict, tiltDegrees, myChoice, canVote, showResults));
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
