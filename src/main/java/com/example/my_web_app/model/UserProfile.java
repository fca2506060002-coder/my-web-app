package com.example.my_web_app.model;

import java.util.List;

/**
 * Everything shown on a public user page. followedByViewer is true only when the person
 * viewing the page is logged in and already follows this user.
 */
public record UserProfile(
		long id,
		String username,
		long followingCount,
		long followerCount,
		List<TrialSummary> trials,
		boolean followedByViewer) {

	public UserProfile {
		trials = List.copyOf(trials);
	}
}
