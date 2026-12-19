package com.example.my_web_app.model;

import java.util.Optional;

/**
 * What the balance scale on a trial page shows to one viewer (spec 003, data-model.md "BalanceView").
 * When showResults is false the verdict is NONE and the beam is level, so the page reveals nothing
 * about the votes before the viewer has voted.
 */
public record BalanceView(
		long trialId,
		TrialResults results,
		BalanceVerdict verdict,
		double tiltDegrees,
		Optional<String> myChoice,
		boolean canVote,
		boolean showResults) {
}
