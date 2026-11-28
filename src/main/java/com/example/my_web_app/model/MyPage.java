package com.example.my_web_app.model;

import java.util.List;

public record MyPage(String username, List<TrialSummary> trials) {

	public MyPage {
		trials = List.copyOf(trials);
	}
}
