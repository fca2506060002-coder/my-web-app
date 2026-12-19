package com.example.my_web_app.model;

import java.time.OffsetDateTime;

public record TrialDetail(
		long id,
		String title,
		String situation,
		String claimA,
		String claimB,
		OffsetDateTime createdAt,
		long likeCount,
		long authorId,
		String authorName,
		TrialCategory category,
		boolean allowComments) {

	public String createdDate() {
		return DateDisplay.format(createdAt);
	}
}
