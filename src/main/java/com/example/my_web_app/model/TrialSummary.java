package com.example.my_web_app.model;

import java.time.OffsetDateTime;

public record TrialSummary(
		long id,
		String title,
		OffsetDateTime createdAt,
		long likeCount,
		long authorId,
		String authorName,
		TrialCategory category) {

	public String createdDate() {
		return DateDisplay.format(createdAt);
	}
}
