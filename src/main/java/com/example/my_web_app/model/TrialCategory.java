package com.example.my_web_app.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * Fixed categories a trial can belong to. The code is stored in the database
 * (trials.category, limited by a CHECK constraint) and the label is shown on screen.
 */
public enum TrialCategory {

	CHEATING("浮気"),
	VALUES("価値観"),
	MONEY("お金"),
	CONTACT("連絡頻度"),
	OTHER("その他");

	private final String label;

	TrialCategory(String label) {
		this.label = label;
	}

	public String code() {
		return name();
	}

	public String label() {
		return label;
	}

	public static Optional<TrialCategory> fromCode(String code) {
		if (code == null) {
			return Optional.empty();
		}
		return Arrays.stream(values())
				.filter(category -> category.name().equals(code))
				.findFirst();
	}
}
