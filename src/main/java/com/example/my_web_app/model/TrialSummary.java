package com.example.my_web_app.model;

import java.time.OffsetDateTime;

public record TrialSummary(
		long id,
		String title,
		OffsetDateTime createdAt,
		long likeCount) {

	public String createdDate() {
		return DateDisplay.format(createdAt);
	}
}
