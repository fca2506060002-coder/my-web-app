package com.example.my_web_app.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

import com.example.my_web_app.model.BalanceVerdict;

/**
 * Turns vote counts into the balance scale's verdict and beam angle
 * (spec 003 FR-005 and FR-007; rules in data-model.md "判定規則").
 * The arguments are the counts for "Aが悪い" (aBad), "Bが悪い" (bBad) and "どちらも悪くない" (neither).
 */
@Component
public class BalanceVerdictCalculator {

	static final double MAX_TILT_DEGREES = 18.0;

	public BalanceVerdict verdict(long aBad, long bBad, long neither) {
		long total = aBad + bBad + neither;
		if (total == 0) {
			return BalanceVerdict.NONE;
		}
		if (aBad > bBad && aBad > neither) {
			return BalanceVerdict.A_BAD;
		}
		if (bBad > aBad && bBad > neither) {
			return BalanceVerdict.B_BAD;
		}
		return BalanceVerdict.DRAW;
	}

	/**
	 * Returns the beam angle in degrees: negative tilts toward A, positive toward B, 0 is level.
	 * Only an A_BAD or B_BAD verdict tilts the beam, by 18 x (difference between A and B) / total.
	 */
	public double tiltDegrees(long aBad, long bBad, long neither) {
		long total = aBad + bBad + neither;
		return switch (verdict(aBad, bBad, neither)) {
			case A_BAD -> -roundedTilt(aBad - bBad, total);
			case B_BAD -> roundedTilt(bBad - aBad, total);
			case DRAW, NONE -> 0.0;
		};
	}

	// Rounds the size of the angle half-up to one decimal place, so A and B sides stay mirror images.
	private static double roundedTilt(long difference, long total) {
		return BigDecimal.valueOf(MAX_TILT_DEGREES)
				.multiply(BigDecimal.valueOf(difference))
				.divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP)
				.doubleValue();
	}
}
