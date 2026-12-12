package com.example.my_web_app.model;

import java.util.Optional;

public record TrialResults(
		long totalVotes,
		ChoiceResult aBad,
		ChoiceResult bBad,
		ChoiceResult neither) {

	public record ChoiceResult(long voteCount, Optional<Integer> percentage) {
	}
}
