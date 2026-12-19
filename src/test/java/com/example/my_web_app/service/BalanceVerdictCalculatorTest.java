package com.example.my_web_app.service;

import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.example.my_web_app.model.BalanceVerdict;

import static org.assertj.core.api.Assertions.assertThat;

class BalanceVerdictCalculatorTest {

	private BalanceVerdictCalculator calculator;

	@BeforeEach
	void setUp() {
		calculator = new BalanceVerdictCalculator();
	}

	@ParameterizedTest(name = "{5}: A={0} B={1} N={2} -> {3}, {4}")
	@MethodSource("votesAndExpectedBalance")
	void decidesVerdict(long aBad, long bBad, long neither,
			BalanceVerdict expectedVerdict, double expectedTilt, String purpose) {
		assertThat(calculator.verdict(aBad, bBad, neither)).isEqualTo(expectedVerdict);
	}

	@ParameterizedTest(name = "{5}: A={0} B={1} N={2} -> {3}, {4}")
	@MethodSource("votesAndExpectedBalance")
	void computesTiltDegrees(long aBad, long bBad, long neither,
			BalanceVerdict expectedVerdict, double expectedTilt, String purpose) {
		assertThat(calculator.tiltDegrees(aBad, bBad, neither)).isEqualTo(expectedTilt);
	}

	// The 13 rows of "テスト用の表" in specs/003-balance-vote/data-model.md, in the same order.
	private static Stream<Arguments> votesAndExpectedBalance() {
		return Stream.of(
				Arguments.of(0L, 0L, 0L, BalanceVerdict.NONE, 0.0, "票がない"),
				Arguments.of(6L, 2L, 2L, BalanceVerdict.A_BAD, -7.2, "spec US2-1 の例"),
				Arguments.of(2L, 6L, 2L, BalanceVerdict.B_BAD, 7.2, "左右反転"),
				Arguments.of(1L, 0L, 0L, BalanceVerdict.A_BAD, -18.0, "上限"),
				Arguments.of(0L, 1L, 0L, BalanceVerdict.B_BAD, 18.0, "上限"),
				Arguments.of(51L, 49L, 0L, BalanceVerdict.A_BAD, -0.4, "僅差は小さく傾く（US2-5）"),
				Arguments.of(90L, 10L, 0L, BalanceVerdict.A_BAD, -14.4, "大差は大きく傾く（US2-5）"),
				Arguments.of(3L, 3L, 1L, BalanceVerdict.DRAW, 0.0, "A と B が同数"),
				Arguments.of(3L, 1L, 3L, BalanceVerdict.DRAW, 0.0, "N が A と同数"),
				Arguments.of(3L, 1L, 5L, BalanceVerdict.DRAW, 0.0, "N が最多"),
				Arguments.of(2L, 2L, 2L, BalanceVerdict.DRAW, 0.0, "三つとも同数"),
				Arguments.of(0L, 0L, 4L, BalanceVerdict.DRAW, 0.0, "N だけ"),
				Arguments.of(5L, 4L, 4L, BalanceVerdict.A_BAD, -1.4, "A が僅差で最多"));
	}
}
