package com.example.my_web_app.model;

import jakarta.validation.constraints.NotBlank;

import com.example.my_web_app.validation.CodePointSize;

public class TrialSubmissionForm {

	@NotBlank
	@CodePointSize(min = 1, max = 100, strip = true)
	private String title;

	@NotBlank
	@CodePointSize(min = 1, max = 1000, strip = true)
	private String situation;

	@NotBlank
	@CodePointSize(min = 1, max = 500, strip = true)
	private String claimA;

	@NotBlank
	@CodePointSize(min = 1, max = 500, strip = true)
	private String claimB;

	@NotBlank(message = "カテゴリを選んでください")
	private String category;

	private boolean allowComments = true;

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getSituation() {
		return situation;
	}

	public void setSituation(String situation) {
		this.situation = situation;
	}

	public String getClaimA() {
		return claimA;
	}

	public void setClaimA(String claimA) {
		this.claimA = claimA;
	}

	public String getClaimB() {
		return claimB;
	}

	public void setClaimB(String claimB) {
		this.claimB = claimB;
	}

	public String getCategory() {
		return category;
	}

	public void setCategory(String category) {
		this.category = category;
	}

	public boolean isAllowComments() {
		return allowComments;
	}

	public void setAllowComments(boolean allowComments) {
		this.allowComments = allowComments;
	}
}
