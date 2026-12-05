package com.example.my_web_app.model;

import jakarta.validation.constraints.NotBlank;

import com.example.my_web_app.validation.CodePointSize;

public class CommentForm {

	@NotBlank
	@CodePointSize(min = 1, max = 1000, strip = true)
	private String body;

	public String getBody() {
		return body;
	}

	public void setBody(String body) {
		this.body = body;
	}
}
