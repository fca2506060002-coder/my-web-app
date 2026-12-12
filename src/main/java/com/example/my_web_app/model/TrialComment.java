package com.example.my_web_app.model;

import java.time.OffsetDateTime;

public record TrialComment(
		long id,
		String authorName,
		String body,
		OffsetDateTime createdAt) {

	public String createdDate() {
		return DateDisplay.format(createdAt);
	}
}
