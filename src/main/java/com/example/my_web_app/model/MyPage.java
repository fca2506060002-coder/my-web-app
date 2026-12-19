package com.example.my_web_app.model;

import java.util.List;

public record MyPage(
		String username,
		List<TrialSummary> trials,
		List<UserLink> following,
		List<UserLink> followers) {

	public MyPage {
		trials = List.copyOf(trials);
		following = List.copyOf(following);
		followers = List.copyOf(followers);
	}

	public int followingCount() {
		return following.size();
	}

	public int followerCount() {
		return followers.size();
	}
}
